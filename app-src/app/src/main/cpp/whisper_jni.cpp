// JNI bridge between Yiayia Says' Kotlin speech code and the vendored whisper.cpp.
// Exposes model load / transcribe / release to com.joe.yiayiasays.speech.WhisperNative.
#include <jni.h>
#include <whisper.h>
#include <android/log.h>
#include <cstdint>
#include <string>
#include <vector>

#define LOG_TAG "YiayiaSaysWhisper"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Make a byte string safe for JNI NewStringUTF, which requires valid Modified
// UTF-8 and aborts the process (via CheckJNI in debug builds) on invalid input.
// Any invalid UTF-8 sequence is replaced with U+FFFD. Whisper's Greek output is
// BMP, so standard UTF-8 sanitization is sufficient here.
static std::string sanitizeForJni(const std::string &in) {
    static const char kReplacement[] = "\xEF\xBF\xBD"; // U+FFFD
    std::string out;
    out.reserve(in.size());
    const size_t n = in.size();
    size_t i = 0;
    while (i < n) {
        const unsigned char c = static_cast<unsigned char>(in[i]);
        int extra = 0;        // expected continuation-byte count
        unsigned int cp = 0;  // leading-byte payload
        if (c < 0x80) {                    // ASCII fast path
            out.push_back(in[i++]);
            continue;
        } else if ((c & 0xE0) == 0xC0) { extra = 1; cp = c & 0x1Fu; }
        else if ((c & 0xF0) == 0xE0)     { extra = 2; cp = c & 0x0Fu; }
        else if ((c & 0xF8) == 0xF0)     { extra = 3; cp = c & 0x07Fu; }
        else {                             // invalid leading byte
            out += kReplacement;
            ++i;
            continue;
        }
        if (i + static_cast<size_t>(extra) >= n) { // truncated sequence
            out += kReplacement;
            ++i;
            continue;
        }
        bool valid = true;
        unsigned int val = cp;
        for (int k = 1; k <= extra; ++k) {
            const unsigned char cc = static_cast<unsigned char>(in[i + k]);
            if ((cc & 0xC0) != 0x80) { valid = false; break; }
            val = (val << 6) | (cc & 0x3F);
        }
        if (!valid ||
            (extra == 1 && val < 0x80) ||        // overlong
            (extra == 2 && val < 0x800) ||
            (extra == 3 && val < 0x10000) ||
            (val >= 0xD800 && val <= 0xDFFF) ||  // UTF-16 surrogate
            val > 0x10FFFF) {                    // out of range
            out += kReplacement;
            ++i;
            continue;
        }
        out.append(in, i, static_cast<size_t>(extra) + 1);
        i += static_cast<size_t>(extra) + 1;
    }
    return out;
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_joe_yiayiasays_speech_WhisperNative_init(JNIEnv *env, jobject /*thiz*/, jstring modelPath) {
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    whisper_context_params cparams = whisper_context_default_params();
    // Force CPU-only inference. whisper_context_default_params() defaults use_gpu
    // to TRUE, so it MUST be explicitly disabled here. On some Adreno
    // GPU the Vulkan backend returns success (rc=0) but corrupted segment text
    // (invalid UTF-8), which previously aborted transcription through CheckJNI.
    // v0.5.1 shipped without this assignment by mistake, so it silently stayed on
    // the broken GPU path — hence "no crash, but incomprehensible words".
    cparams.use_gpu = false;
    struct whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(modelPath, path);
    if (ctx == nullptr) {
        LOGE("whisper_init_from_file_with_params failed");
    } else {
        LOGI("whisper model loaded");
    }
    return static_cast<jlong>(reinterpret_cast<intptr_t>(ctx));
}

JNIEXPORT jstring JNICALL
Java_com_joe_yiayiasays_speech_WhisperNative_transcribe(JNIEnv *env, jobject /*thiz*/, jlong ctxPtr,
                                                       jfloatArray pcm, jint nThreads, jstring language) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(reinterpret_cast<intptr_t>(ctxPtr));
    if (ctx == nullptr) {
        return env->NewStringUTF("");
    }

    const jsize n = env->GetArrayLength(pcm);
    jfloat *samples = env->GetFloatArrayElements(pcm, nullptr);
    std::vector<float> audio(samples, samples + n);
    env->ReleaseFloatArrayElements(pcm, samples, JNI_ABORT);

    whisper_full_params wparams = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    wparams.n_threads = nThreads > 0 ? nThreads : 4;
    // The caller supplies the language ("el" / "en") and it MUST match the loaded
    // model: the Greek fine-tune for Greek input, the English-only base for
    // English input. (Was hardcoded to "el" before v0.8.0, which made English
    // dictation on the Translate screen impossible.)
    const char *langChars =
        (language != nullptr) ? env->GetStringUTFChars(language, nullptr) : nullptr;
    wparams.language = (langChars != nullptr) ? langChars : "el";
    wparams.translate = false;     // transcribe, do not translate to English
    wparams.print_realtime = false;
    wparams.print_progress = false;
    wparams.print_special = false;
    wparams.print_timestamps = false;
    wparams.no_timestamps = true;
    wparams.vad = false;           // voice activity detection is handled by the recorder

    const int rc = whisper_full(ctx, wparams, audio.data(), static_cast<int>(audio.size()));
    // wparams.language pointed at langChars; whisper_full is done with it.
    if (langChars != nullptr) {
        env->ReleaseStringUTFChars(language, langChars);
    }
    if (rc != 0) {
        LOGE("whisper_full failed rc=%d", rc);
        return env->NewStringUTF("");
    }

    std::string result;
    const int nSeg = whisper_full_n_segments(ctx);
    for (int i = 0; i < nSeg; ++i) {
        const char *t = whisper_full_get_segment_text(ctx, i);
        if (t != nullptr) {
            result += t;
        }
    }

    // Trim leading/trailing whitespace so the UI shows a clean transcript.
    const size_t start = result.find_first_not_of(" \t\n\r");
    if (start == std::string::npos) {
        result.clear();
    } else {
        const size_t end = result.find_last_not_of(" \t\n\r");
        result = result.substr(start, end - start + 1);
    }
    return env->NewStringUTF(sanitizeForJni(result).c_str());
}

JNIEXPORT void JNICALL
Java_com_joe_yiayiasays_speech_WhisperNative_release(JNIEnv * /*env*/, jobject /*thiz*/, jlong ctxPtr) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(reinterpret_cast<intptr_t>(ctxPtr));
    if (ctx != nullptr) {
        whisper_free(ctx);
        LOGI("whisper model freed");
    }
}

} // extern "C"
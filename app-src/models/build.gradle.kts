// Install-time Play Asset Delivery pack — the six large model weight files
// (Opus-MT int8 encoders/decoders + whisper.cpp q8 bins, ~608 MB total).
//
// Why: keeping them out of the base APK puts the base download well under
// Play's size cap while the app stays 100% offline. Install-time packs are
// delivered by Play together with the app at install time — no runtime
// download, no prompts.
//
// No runtime library needed: install-time pack assets are served through the
// standard android.content.res.AssetManager — the same context.assets.open()
// calls MarianTranslator/WhisperStt already make — so zero app code changes.
// (The com.google.android.play:asset-delivery library is only required for
// fast-follow / on-demand delivery, which this app does not use. That keeps
// the merged-manifest permission surface at RECORD_AUDIO only.)
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("models")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}
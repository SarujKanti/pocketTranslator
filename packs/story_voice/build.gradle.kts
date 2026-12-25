// A Play download pack: Create my story's storyteller voice (about 19 MB), put here by
// tools/voice/fetch_voice.sh. Downloaded the first time Create my story is used (utils/StoryVoice.kt).
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("story_voice")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}

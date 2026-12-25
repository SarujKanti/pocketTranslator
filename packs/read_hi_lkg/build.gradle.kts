// A Play download pack made by tools/packs/split_packs.py: hi lkg stories and rhymes.
// Downloaded by the app when the class is opened (see utils/ContentPacks.kt).
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("read_hi_lkg")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}

// A Play download pack made by tools/packs/split_packs.py: en ukg stories and rhymes.
// Downloaded by the app when the class is opened (see utils/ContentPacks.kt).
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("read_en_ukg")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}

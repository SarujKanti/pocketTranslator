// A Play download pack made by tools/packs/split_packs.py: en class1 stories and rhymes.
// Downloaded by the app when the class is opened (see utils/ContentPacks.kt).
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("read_en_class1")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}

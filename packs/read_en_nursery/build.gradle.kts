// A Play download pack made by tools/packs/split_packs.py: en nursery stories and rhymes.
// Downloaded by the app when the class is opened (see utils/ContentPacks.kt).
plugins {
    alias(libs.plugins.android.asset.pack)
}

assetPack {
    packName.set("read_en_nursery")
    dynamicDelivery {
        deliveryType.set("on-demand")
    }
}

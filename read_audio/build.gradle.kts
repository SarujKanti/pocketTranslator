plugins {
    alias(libs.plugins.android.asset.pack)
}

// The read-aloud sound of the stories, rhymes, word games and letters. It is too big for the app's
// main part (Google Play allows 200 MB), so Play delivers it as a second part, installed along with
// the app. The app reads it from its assets like any other file.
//
// Only src/main/assets is packaged. parked/ keeps the Hindi and Telugu story and rhyme sound, which
// no screen can play while stories and rhymes stay in English; move it back if that changes.
assetPack {
    packName.set("read_audio")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}

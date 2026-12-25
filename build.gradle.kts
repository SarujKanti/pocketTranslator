// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    // The Play download packs in packs/ (stories and rhymes of each class, the storyteller voice)
    alias(libs.plugins.android.asset.pack) apply false
    // Used only once app/google-services.json is added (Gmail sign-in and coins on the account)
    id("com.google.gms.google-services") version "4.4.2" apply false
}

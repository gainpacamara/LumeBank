// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    // Firebase Auth (Google / Apple / Facebook sign-in). Applied in app/ only once google-services.json exists.
    id("com.google.gms.google-services") version "4.6.0" apply false
}
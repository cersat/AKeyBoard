plugins {
	id("com.android.application")
	id("org.jetbrains.kotlin.android")
}

android {
	namespace = "com.cersat.akeyboard"
	compileSdk = 34

	defaultConfig {
		applicationId = "com.cersat.akeyboard"
		minSdk = 24
		targetSdk = 34
		versionCode = 104
		versionName = "0.1.4"
	}

	val keystorePath = System.getenv("KEYSTORE_FILE")
	signingConfigs {
		if (keystorePath != null) {
			create("release") {
				storeFile = file(keystorePath)
				storePassword = System.getenv("KEYSTORE_PASSWORD")
				keyAlias = System.getenv("KEY_ALIAS")
				keyPassword = System.getenv("KEY_PASSWORD")
			}
		}
	}

	buildTypes {
		release {
			isMinifyEnabled = false
			if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
		}
	}

	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}

	kotlinOptions {
		jvmTarget = "17"
	}
}

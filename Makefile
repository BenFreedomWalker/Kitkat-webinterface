SDK ?= $(HOME)/android-sdk
PLATFORM ?= $(SDK)/platforms/android-35/android.jar
BUILD_TOOLS ?= $(SDK)/build-tools/35.0.0
AAPT := $(BUILD_TOOLS)/aapt
D8 := $(BUILD_TOOLS)/d8
ZIPALIGN := $(BUILD_TOOLS)/zipalign
APKSIGNER := $(BUILD_TOOLS)/apksigner

SRC := $(shell find app/src -name '*.java')
KEYSTORE ?= $(HOME)/.android/kitkat-webinterface.keystore
KEY_ALIAS ?= androiddebugkey
KEYSTORE_PASS ?= android
KEY_PASS ?= $(KEYSTORE_PASS)
APK := build/kitkat-webinterface.apk

.PHONY: all clean
all: $(APK)

$(APK): $(SRC) app/src/main/AndroidManifest.xml
	mkdir -p build/classes build/dex
	javac -source 8 -target 8 -bootclasspath $(PLATFORM) -d build/classes $(SRC)
	$(D8) --min-api 19 --lib $(PLATFORM) --output build/dex $$(find build/classes -name '*.class')
	$(AAPT) package -f -M app/src/main/AndroidManifest.xml -I $(PLATFORM) -F build/app.unsigned.apk
	cd build && zip -q -j app.unsigned.apk dex/classes.dex
	$(ZIPALIGN) -f 4 build/app.unsigned.apk build/aligned.apk
	@if [ ! -f "$(KEYSTORE)" ]; then \
		mkdir -p "$$(dirname "$(KEYSTORE)")"; \
		keytool -genkeypair -noprompt -keystore "$(KEYSTORE)" -storepass "$(KEYSTORE_PASS)" -keypass "$(KEY_PASS)" -alias "$(KEY_ALIAS)" -dname "CN=Kitkat Web Interface" -keyalg RSA -keysize 2048 -validity 10000; \
	fi
	$(APKSIGNER) sign --ks "$(KEYSTORE)" --ks-pass pass:$(KEYSTORE_PASS) --ks-key-alias "$(KEY_ALIAS)" --key-pass pass:$(KEY_PASS) --out $@ build/aligned.apk
	$(APKSIGNER) verify $@

clean:
	rm -rf build

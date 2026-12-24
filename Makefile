SDK ?= $(HOME)/android-sdk
PLATFORM := $(SDK)/platforms/android-35/android.jar
BUILD_TOOLS := $(SDK)/build-tools/35.0.0
SRC := $(shell find app/src -name '*.java')

KEYSTORE_PASS ?= android\nKEY_PASS ?= $(KEYSTORE_PASS)\n\nall: build/kitkat-webinterface.apk

build/kitkat-webinterface.apk: $(SRC) app/src/main/AndroidManifest.xml
	mkdir -p build/classes build/dex
	javac -source 8 -target 8 -bootclasspath $(PLATFORM) -d build/classes $(SRC)
	$(BUILD_TOOLS)/d8 --min-api 19 --lib $(PLATFORM) --output build/dex $$(find build/classes -name '*.class')
	$(BUILD_TOOLS)/aapt package -f -M app/src/main/AndroidManifest.xml -I $(PLATFORM) -F build/app.unsigned.apk
	cd build && zip -q -j app.unsigned.apk dex/classes.dex
	$(BUILD_TOOLS)/zipalign -f 4 build/app.unsigned.apk build/aligned.apk
	test -n "$(KEYSTORE)" && test -n "$(KEY_ALIAS)"
	$(BUILD_TOOLS)/apksigner sign --ks "$(KEYSTORE)" --ks-pass pass:$(KEYSTORE_PASS) --ks-key-alias "$(KEY_ALIAS)" --key-pass pass:$(KEY_PASS) --out $@ build/aligned.apk

clean:
	rm -rf build
.PHONY: all clean

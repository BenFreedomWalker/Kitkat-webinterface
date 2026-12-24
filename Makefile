SDK ?= $(HOME)/android-sdk
PLATFORM := $(SDK)/platforms/android-35/android.jar
BUILD_TOOLS := $(SDK)/build-tools/35.0.0
SRC := $(shell find app/src -name '*.java')
PKG := com.benfreedomwalker.kitkatwebinterface

all: build/kitkat-webinterface.apk

build/kitkat-webinterface.apk: $(SRC) app/src/main/AndroidManifest.xml
	mkdir -p build/classes build/dex
	javac -source 7 -target 7 -bootclasspath $(PLATFORM) -d build/classes $(SRC)
	$(BUILD_TOOLS)/d8 --min-api 19 --lib $(PLATFORM) --output build/dex $$(find build/classes -name '*.class')
	$(BUILD_TOOLS)/aapt package -f -M app/src/main/AndroidManifest.xml -I $(PLATFORM) -F build/app.unsigned.apk
	cd build && zip -q -r app.unsigned.apk dex
	$(BUILD_TOOLS)/zipalign -f 4 build/app.unsigned.apk build/aligned.apk
	$(BUILD_TOOLS)/apksigner sign --ks $(KEYSTORE) --ks-key-alias $(KEY_ALIAS) --out $@ build/aligned.apk

clean:
	rm -rf build
.PHONY: all clean

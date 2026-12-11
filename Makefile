# Slopstream. Everything runs in Docker; no host toolchain needed.
#
#   make test         JVM tests: core policy, YouTube parsers, app Robolectric tests (offline)
#   make smoke        live checks against YouTube (network): feeds, Shorts split, stream plan
#   make smoke-floatplane  read-only report from your Floatplane account (FP_CLIENT_ID,
#                     FP_BEARER, FP_SESSION, or SP_SESSION for Sauce+; see FloatplaneSmokeTest)
#   make release      the APK to use: optimized, signed with your release key
#                     -> build-output/slopstream-release.apk (run make keystore once first)
#   make build        debug APK for development only (slow: debuggable, no R8)
#                     -> build-output/slopstream-debug.apk, id com.xblackbytesx.slopstream.debug
#   make lint         Android lint
#   make screenshots  render the main screens (phone + TV) -> build-output/screenshots/
#   make showcase     the README's pictures from the demo channels -> docs/screenshots/
#                     (run `python3 demo/fetch.py` once first; see demo/README.md)
#   make keystore     create the release signing key and keystore.properties (once); with
#                     a key already in keystore/, asks its password and writes keystore.properties
#   make install      adb install the release APK

COMPOSE = docker compose -f docker/docker-compose.yml

.PHONY: test smoke smoke-floatplane build release lint screenshots showcase keystore install

test:
	$(COMPOSE) run --rm --build test

smoke:
	$(COMPOSE) run --rm --build smoke

smoke-floatplane:
	$(COMPOSE) run --rm --build smoke-floatplane

build:
	$(COMPOSE) run --rm --build build

release:
	$(COMPOSE) run --rm --build build-release

lint:
	$(COMPOSE) run --rm --build lint

screenshots:
	$(COMPOSE) run --rm --build screenshots

showcase:
	@[ -n "$$(ls demo/.cache 2>/dev/null)" ] || { echo "no demo/.cache: run python3 demo/fetch.py first"; exit 1; }
	$(COMPOSE) run --rm --build showcase

keystore:
	$(COMPOSE) run --rm --build keystore

install:
	@[ -f build-output/slopstream-release.apk ] || { echo "no signed build-output/slopstream-release.apk: run make keystore (once), then make release"; exit 1; }
	adb install -r build-output/slopstream-release.apk

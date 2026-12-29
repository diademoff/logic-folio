.PHONY: help ci ci-spec check-layers check-modularity test-layers

GRADLE_FLAGS ?=

help:
	@echo "Logic Folio verification targets:"
	@echo "  make ci                Run ci-spec and all tests, build release, check merged permissions"
	@echo "  make ci-spec           Run all specification, layer, modularity, and fixture checks"
	@echo "  make check-layers      Run layer, manifest, token, LOC, and fixture checks"
	@echo "  make test-layers       Run unit tests for tools/ci/check_layers.py"
	@echo "  make check-modularity  Run test-layers + check-layers"

test-layers:
	python3 tools/ci/test_layers.py

check-layers:
	python3 tools/ci/check_layers.py

check-modularity:
	bash tools/ci/check_modularity.sh

ci-spec: check-modularity
	@echo "ci-spec passed."

ci: ci-spec
	./gradlew --no-daemon --max-workers=2 $(GRADLE_FLAGS) \
		testAll :app:assembleRelease :app:verifyReleaseManifest

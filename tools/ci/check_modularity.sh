#!/usr/bin/env bash
set -euo pipefail

python3 tools/ci/test_layers.py
python3 tools/ci/check_layers.py
echo "Modularity and layer checks passed."

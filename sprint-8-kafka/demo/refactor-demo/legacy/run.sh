#!/usr/bin/env sh
# Usage: ./run.sh demo | test
set -e
cd "$(dirname "$0")"
rm -rf build && javac -d build $(find src test -name '*.java')
case "${1:-test}" in
  demo) java -cp build shop.legacy.CheckoutProcessor ;;
  *)    java -cp build shop.legacy.CheckoutProcessorTest ;;
esac

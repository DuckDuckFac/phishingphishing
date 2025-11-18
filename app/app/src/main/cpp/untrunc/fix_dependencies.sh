#!/bin/bash
# Comprehensive dependency fixer for Android compatibility
# Fixes ALL Linux-specific dependencies

SO_FILE="$1"

if [ ! -f "$SO_FILE" ]; then
    echo "❌ Error: File not found: $SO_FILE"
    exit 1
fi

echo "🔍 Analyzing dependencies of: $SO_FILE"

# Install patchelf if not available
if ! command -v patchelf >/dev/null 2>&1; then
    echo "📦 Installing patchelf..."
    apt-get update -qq && apt-get install -y -qq patchelf binutils > /dev/null 2>&1
fi

# Show current dependencies
echo ""
echo "📋 Current dependencies:"
readelf -d "$SO_FILE" 2>/dev/null | grep NEEDED || echo "  (readelf not available)"

# List of problematic dependencies to fix
# Android doesn't have versioned libraries or Linux-specific libraries
PROBLEMATIC_DEPS=(
    "libgcc_s.so.1"
    "libm.so.6"
    "libc.so.6"
    "libstdc++.so.6"
    "ld-linux-aarch64.so.1"
)

FIXED_COUNT=0
FAILED_COUNT=0

echo ""
echo "🔧 Fixing Android-incompatible dependencies..."

for dep in "${PROBLEMATIC_DEPS[@]}"; do
    if readelf -d "$SO_FILE" 2>/dev/null | grep -q "$dep"; then
        echo ""
        echo "⚠️  Found: $dep"
        
        # Try to remove it
        if patchelf --remove-needed "$dep" "$SO_FILE" 2>&1; then
            echo "✅ Removed: $dep"
            FIXED_COUNT=$((FIXED_COUNT + 1))
        else
            echo "❌ Failed to remove: $dep"
            FAILED_COUNT=$((FAILED_COUNT + 1))
        fi
    fi
done

# Summary
echo ""
echo "📊 Summary:"
echo "  - Fixed: $FIXED_COUNT dependencies"
echo "  - Failed: $FAILED_COUNT dependencies"

# Final check
echo ""
echo "📊 Final dependencies:"
if command -v readelf >/dev/null 2>&1; then
    FINAL_DEPS=$(readelf -d "$SO_FILE" | grep NEEDED)
    echo "$FINAL_DEPS"
    
    # Check for any remaining problematic dependencies
    HAS_PROBLEMS=0
    for dep in "${PROBLEMATIC_DEPS[@]}"; do
        if echo "$FINAL_DEPS" | grep -q "$dep"; then
            echo ""
            echo "❌ WARNING: $dep dependency still exists!"
            HAS_PROBLEMS=1
        fi
    done
    
    if [ $HAS_PROBLEMS -eq 0 ]; then
        echo ""
        echo "✅ All problematic dependencies removed!"
        echo "✅ Library should work on Android now"
        exit 0
    else
        echo ""
        echo "❌ Some problematic dependencies remain"
        echo "   This library may fail to load on Android"
        exit 1
    fi
else
    echo "  (readelf not available - cannot verify)"
    exit 0
fi


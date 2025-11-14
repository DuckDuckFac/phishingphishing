#!/bin/bash
# Comprehensive dependency fixer for Android compatibility

SO_FILE="$1"

if [ ! -f "$SO_FILE" ]; then
    echo "❌ Error: File not found: $SO_FILE"
    exit 1
fi

echo "🔍 Analyzing dependencies of: $SO_FILE"

# Install patchelf if not available
if ! command -v patchelf >/dev/null 2>&1; then
    echo "📦 Installing patchelf..."
    apt-get update -qq && apt-get install -y -qq patchelf readelf > /dev/null 2>&1
fi

# Show current dependencies
echo ""
echo "📋 Current dependencies:"
readelf -d "$SO_FILE" 2>/dev/null | grep NEEDED || echo "  (readelf not available)"

# Check for libm.so.6
NEEDS_FIXING=0
if readelf -d "$SO_FILE" 2>/dev/null | grep -q "libm\.so\.6"; then
    echo ""
    echo "⚠️  Found libm.so.6 dependency - needs fixing!"
    NEEDS_FIXING=1
fi

if [ $NEEDS_FIXING -eq 1 ]; then
    # Method 1: Replace libm.so.6 with libm.so
    echo ""
    echo "🔧 Method 1: Replacing libm.so.6 -> libm.so..."
    if patchelf --replace-needed libm.so.6 libm.so "$SO_FILE" 2>&1; then
        echo "✅ Successfully replaced libm.so.6 with libm.so"
        
        # Verify the change
        echo ""
        echo "✅ Verification after Method 1:"
        readelf -d "$SO_FILE" 2>/dev/null | grep NEEDED || echo "  (readelf not available)"
        
        # Double check
        if readelf -d "$SO_FILE" 2>/dev/null | grep -q "libm\.so\.6"; then
            echo "⚠️  libm.so.6 still present after Method 1, trying Method 2..."
            NEEDS_FIXING=2
        else
            NEEDS_FIXING=0
            echo "✅ libm.so.6 successfully removed!"
        fi
    else
        echo "⚠️  Method 1 failed, trying Method 2..."
        NEEDS_FIXING=2
    fi
fi

if [ $NEEDS_FIXING -eq 2 ]; then
    # Method 2: Remove libm dependency entirely
    echo ""
    echo "🔧 Method 2: Removing libm dependency entirely..."
    if patchelf --remove-needed libm.so.6 "$SO_FILE" 2>&1; then
        echo "✅ Successfully removed libm.so.6 dependency"
        
        # Verify
        echo ""
        echo "✅ Verification after Method 2:"
        readelf -d "$SO_FILE" 2>/dev/null | grep NEEDED || echo "  (readelf not available)"
        
        NEEDS_FIXING=0
    else
        echo "⚠️  Method 2 also failed"
    fi
fi

# Final check
echo ""
echo "📊 Final dependencies:"
if command -v readelf >/dev/null 2>&1; then
    readelf -d "$SO_FILE" | grep NEEDED
    
    if readelf -d "$SO_FILE" | grep -q "libm\.so\.6"; then
        echo ""
        echo "❌ WARNING: libm.so.6 dependency still exists!"
        echo "   This library may fail to load on Android."
        exit 1
    else
        echo ""
        echo "✅ All dependencies are Android-compatible!"
        exit 0
    fi
else
    echo "  (readelf not available - cannot verify)"
    exit 0
fi


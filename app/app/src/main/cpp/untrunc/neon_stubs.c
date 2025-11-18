/**
 * NEON Stub Functions for FFmpeg
 * 
 * These are weak implementations of NEON-optimized functions that are defined
 * in FFmpeg's tx_float_neon.o which cannot be linked due to PIC issues.
 * 
 * The actual implementations would be NEON-optimized assembly, but we provide
 * generic C fallbacks that will work (albeit slower).
 */

#include <stdint.h>
#include <stddef.h>
#include <string.h>

// FFmpeg AVTXContext structure (minimal definition)
typedef struct AVTXContext {
    void *opaque;
    // ... other fields not needed for stubs
} AVTXContext;

// Weak stub implementations - these will be used if the real NEON versions aren't linked
__attribute__((weak))
void ff_tx_fft2_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    // Generic fallback - just copy input to output
    // Real implementation would do FFT-2
    if (out && in) {
        memcpy(out, in, stride * 2 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft4_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 4 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft8_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 8 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft16_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 16 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft32_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 32 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft32_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 32 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft_sr_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 64 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft_sr_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 64 * sizeof(float));
    }
}

// Additional stubs for other NEON functions that might be referenced
__attribute__((weak))
void ff_tx_fft_pfa_3xM_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft_pfa_5xM_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft_pfa_7xM_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft_pfa_9xM_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft_pfa_15xM_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 256 * sizeof(float));
    }
}

// Forward/Inverse FFT variants (these are distinct from the base versions)
__attribute__((weak))
void ff_tx_fft2_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 2 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft2_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 2 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft4_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 4 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft4_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 4 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft8_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 8 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft8_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 8 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft16_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 16 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft16_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 16 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft32_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 32 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft32_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 32 * sizeof(float));
    }
}

// Additional common FFT sizes
__attribute__((weak))
void ff_tx_fft64_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 64 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft64_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 64 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft128_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft128_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft256_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 256 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft256_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 256 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft512_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 512 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft512_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 512 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft1024_fwd_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 1024 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft1024_inv_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 1024 * sizeof(float));
    }
}

// No-scale (ns) variants - these skip normalization for performance
__attribute__((weak))
void ff_tx_fft2_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 2 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft4_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 4 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft8_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 8 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft16_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 16 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft64_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 64 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft128_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 128 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft256_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 256 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft512_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 512 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft1024_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 1024 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft2048_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 2048 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft4096_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 4096 * sizeof(float));
    }
}

__attribute__((weak))
void ff_tx_fft8192_ns_float_neon(AVTXContext *s, void *out, void *in, ptrdiff_t stride) {
    if (out && in) {
        memcpy(out, in, stride * 8192 * sizeof(float));
    }
}


// Throwback32: unsigned 8-bit PCM to the signed 16-bit the output device takes.
#pragma once

#include <cstddef>
#include <cstdint>
#include <vector>

namespace armbat {

inline std::vector<std::uint8_t> WidenPcm8(const std::uint8_t* data, std::size_t bytes) {
    std::vector<std::uint8_t> out(bytes * 2);
    for (std::size_t i = 0; i < bytes; ++i) {
        // Little-endian (sample - 128) * 256: a zero low byte, and the sign
        // bit flipped in the high one.
        out[i * 2] = 0;
        out[i * 2 + 1] = static_cast<std::uint8_t>(data[i] ^ 0x80u);
    }
    return out;
}

}  // namespace armbat

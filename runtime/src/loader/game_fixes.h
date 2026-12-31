// Throwback32 file, GPL-3.0-or-later; see LICENSE.
//
// Small patches to one game's own library, made on the unpacked copy. Each is
// tied to the exact instructions it was written against.
//
// N.O.V.A. 2 HD 1.0.5 (libnova2.so): CMenuSprite::SetSprite takes a sprite that
// failed to load and faults on it (GetHyperFrameFromFModule, address 0x50). The
// patch returns early for a null sprite, as SetSprite already does for a
// negative frame or module. The check sits in the unused end of the code
// segment's last page.
//
// N.O.V.A. 3 1.0.1d (libGloftNAHM.so): every save starts with the name of an
// online identity (Gaia credential 19), and Application::DecryptAndLoad rejects
// a save whose name differs from the current one. CUpgradesManager::Load then
// deletes it and the game starts over. Both DecryptAndLoad and EncryptAndSave
// skip the call that fetches the name, so it is always empty.
#pragma once

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <string_view>
#include <vector>

namespace armbat {

inline bool ApplyNova3SaveFix(std::vector<std::uint8_t>& image) {
    constexpr std::size_t kLoad = 0x1023430;
    constexpr std::size_t kSave = 0x10238dc;
    if (image.size() < kSave + 8) {
        return false;
    }
    const auto word = [&image](std::size_t at) {
        std::uint32_t value = 0;
        std::memcpy(&value, image.data() + at, sizeof(value));
        return value;
    };
    // mov r2, #2; bl GetCredentialDetails; then the first use of the string.
    if (word(kLoad - 8) != 0xe3a01013 || word(kLoad - 4) != 0xe3a02002 ||
        word(kLoad) != 0xebe17cf5 || word(kLoad + 4) != 0xe59d2014 ||
        word(kSave - 8) != 0xe3a02002 || word(kSave - 4) != 0xe3a01013 ||
        word(kSave) != 0xebe17bca || word(kSave + 4) != 0xe59d901c) {
        return false;
    }
    constexpr std::uint32_t kNop = 0xe1a00000;  // mov r0, r0
    std::memcpy(image.data() + kLoad, &kNop, sizeof(kNop));
    std::memcpy(image.data() + kSave, &kNop, sizeof(kNop));
    return true;
}

// Whether `image` was changed.
inline bool ApplyGameFix(std::string_view library, std::vector<std::uint8_t>& image) {
    constexpr std::size_t kBranch = 0x2e06f8;
    constexpr std::size_t kCave = 0x6ebb80;
    if (library == "libGloftNAHM.so") {
        return ApplyNova3SaveFix(image);
    }
    if (library != "libnova2.so" || image.size() < kCave + 12) {
        return false;
    }
    const auto word = [&image](std::size_t at) {
        std::uint32_t value = 0;
        std::memcpy(&value, image.data() + at, sizeof(value));
        return value;
    };
    // str r2, [r0, #16]; orrs r5, r5, r6, lsr #31; beq; add sp, sp, #32;
    // pop {r4-r8, pc}; str r1, [r0, #20]
    if (word(kBranch - 8) != 0xe5802010 || word(kBranch - 4) != 0xe1955fa6 ||
        word(kBranch) != 0x0a000001 || word(kBranch + 4) != 0xe28dd020 ||
        word(kBranch + 8) != 0xe8bd81f0 || word(kBranch + 12) != 0xe5801014 ||
        word(kCave) != 0 || word(kCave + 4) != 0 || word(kCave + 8) != 0) {
        return false;
    }
    // The first program header loading from offset 0 is the code segment; it
    // has to reach over the three new instructions.
    const std::size_t table = word(28);
    const std::size_t count = word(44) & 0xffffu;
    std::size_t code = 0;
    for (std::size_t i = 0; i < count && code == 0; ++i) {
        const std::size_t header = table + 32 * i;
        if (header + 32 <= image.size() && word(header) == 1 && word(header + 4) == 0 &&
            word(header + 16) == kCave - 8) {
            code = header;
        }
    }
    if (code == 0) {
        return false;
    }
    // An ARM branch with condition `op` from `from` to `to`.
    const auto branch = [](std::uint32_t op, std::size_t from, std::size_t to) {
        const auto words = (static_cast<std::int64_t>(to) - static_cast<std::int64_t>(from) - 8) / 4;
        return (op << 24) | (static_cast<std::uint32_t>(words) & 0x00ffffffu);
    };
    const auto put = [&image](std::size_t at, std::uint32_t value) {
        std::memcpy(image.data() + at, &value, sizeof(value));
    };
    put(kCave, 0xe3510000);                                      // cmp r1, #0
    put(kCave + 4, branch(0x1a, kCave + 4, kBranch + 12));       // bne store
    put(kCave + 8, branch(0xea, kCave + 8, kBranch + 4));        // b return
    put(kBranch, branch(0x0a, kBranch, kCave));                  // beq cave
    put(code + 16, kCave + 12);  // p_filesz
    put(code + 20, kCave + 12);  // p_memsz
    return true;
}

}  // namespace armbat

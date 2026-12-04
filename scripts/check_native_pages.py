"""Check that every bundled 64-bit ELF PT_LOAD segment supports 16 KB pages."""

import struct
import sys
from zipfile import ZipFile


def check(path):
    found = set()
    with ZipFile(path) as apk:
        for name in apk.namelist():
            parts = name.split("/")
            if len(parts) != 3 or parts[0] != "lib" or parts[1] not in ("arm64-v8a", "x86_64") or not name.endswith(".so"):
                continue
            found.add(parts[1])
            data = apk.read(name)
            if data[:6] != b"\x7fELF\x02\x01":
                raise ValueError(f"{name}: expected a little-endian ELF64 library.")
            offset = struct.unpack_from("<Q", data, 32)[0]
            entry_size, count = struct.unpack_from("<HH", data, 54)
            alignments = []
            for segment in range(count):
                header = offset + segment * entry_size
                if struct.unpack_from("<I", data, header)[0] == 1:
                    alignment = struct.unpack_from("<Q", data, header + 48)[0]
                    alignments.append(alignment)
                    if alignment < 16 * 1024:
                        raise ValueError(f"{name}: PT_LOAD aligned to {alignment}, below 16 KB.")
            if not alignments:
                raise ValueError(f"{name}: no loadable segments.")
            print(f"{name}: PT_LOAD alignments {alignments}")
    if found != {"arm64-v8a", "x86_64"}:
        raise ValueError(f"Expected both 64-bit ABIs, found {sorted(found)}")


if __name__ == "__main__":
    check(sys.argv[1])

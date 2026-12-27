"""Prints the entitlements a simulator reads from an app's binary and fails without a keychain access group of its own.

Xcode signs a simulator's app ad hoc and links its entitlements into the section __TEXT,__entitlements, which is where the simulator looks;
`codesign -d --entitlements` shows only what the signature holds, which is something else there. Without a group, the Keychain answers
errSecMissingEntitlement (-34018).
Usage: python3 scripts/ios/entitlements.py <binary> <bundle id>
"""

import plistlib
import struct
import sys

MH_MAGIC_64 = 0xFEEDFACF
LC_SEGMENT_64 = 0x19


def section(binary, segment_name, section_name):
    """The bytes of a section of a thin 64-bit Mach-O file, or None without it."""
    magic, _, _, _, commands, _, _, _ = struct.unpack_from("<8I", binary, 0)
    if magic != MH_MAGIC_64:
        sys.exit("not a thin 64-bit Mach-O file")
    at = 32
    for _ in range(commands):
        command, size = struct.unpack_from("<2I", binary, at)
        if command == LC_SEGMENT_64:
            count = struct.unpack_from("<I", binary, at + 64)[0]
            for i in range(count):
                name, segment, _, length, offset = struct.unpack_from("<16s16sQQI", binary, at + 72 + 80 * i)
                if name.rstrip(b"\0") == section_name and segment.rstrip(b"\0") == segment_name:
                    return binary[offset : offset + length]
        at += size
    return None


def main():
    path, bundle = sys.argv[1:]
    with open(path, "rb") as file:
        found = section(file.read(), b"__TEXT", b"__entitlements")
    if found is None:
        sys.exit(f"{path} has no entitlements for the simulator, so the Keychain refuses it (-34018)")
    entitlements = plistlib.loads(found.rstrip(b"\0"))
    print(f"entitlements of {path}: {entitlements}")
    groups = entitlements.get("keychain-access-groups", [])
    if not any(group == bundle or group.endswith("." + bundle) for group in groups):
        sys.exit(f"no keychain access group of {bundle} in {groups}, so the Keychain refuses the app (-34018)")


main()

#!/system/bin/sh
#
# Copyright (C) 2026 The LineageOS Project
#
# SPDX-License-Identifier: Apache-2.0
#
# Tell what the inactive A/B slot boots, in sys.other_slot.os:
#   android  an Android boot image
#   empty    nothing
#   foreign  anything else, like U-Boot for a Linux distribution
#   unknown  the check didn't finish (set by init before it starts)
# The Updater installs to the inactive slot only if it is android or empty.
# The recovery has the same check (patches/bootable_recovery.patch).

case "$(getprop ro.boot.slot_suffix)" in
	_a) boot=/dev/block/by-name/boot_b ;;
	_b) boot=/dev/block/by-name/boot_a ;;
	*) exit 1 ;;
esac

header() {
	dd if="$boot" bs=4096 count=1 2>/dev/null
}

# Count the bytes that are not zero.
nonzero() {
	tr -d '\0' | wc -c
}

[ "$(header | wc -c)" -eq 4096 ] || exit 1

# U-Boot comes in an Android boot image too, but without a ramdisk (its size
# is at offset 16) and without the androidboot options.
if [ "$(header | nonzero)" -eq 0 ]; then
	os=empty
elif [ "$(header | head -c 8)" = 'ANDROID!' ] &&
		[ "$(header | tail -c +17 | head -c 4 | nonzero)" -ne 0 ] &&
		header | tr '\0' '\n' | grep -q 'androidboot\.'; then
	os=android
else
	os=foreign
fi
setprop sys.other_slot.os "$os"

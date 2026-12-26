#!/usr/bin/env python3
"""リリース APK に、ML Kit が起動時に名前で探す部品のコンストラクタが残っているかを確かめる。

R8 の縮小で ComponentRegistrar の実装から引数なしのコンストラクタが消えると、
ビルドもテストも通るのに、端末内 AI（Gemini Nano）がどの端末でも使えなくなる。
外部のツールは使わず、APK の中の dex を直接読む。

使い方: python3 .github/ci/check_release_apk.py app-release.apk
"""
import struct
import sys
import zipfile

REGISTRAR = "Lcom/google/firebase/components/ComponentRegistrar;"


class Dex:
    def __init__(self, data):
        self.data = data
        # header_item の string_ids_size（0x38）から class_defs_off（0x64）まで
        (_, self.strings, _, self.types, _, self.protos, _, _, _, self.methods,
         self.class_count, self.classes) = struct.unpack_from("<12I", data, 0x38)

    def uleb(self, pos):
        value = shift = 0
        while True:
            byte = self.data[pos]
            pos += 1
            value |= (byte & 0x7F) << shift
            if byte < 0x80:
                return value, pos
            shift += 7

    def string(self, index):
        pos, = struct.unpack_from("<I", self.data, self.strings + 4 * index)
        _, pos = self.uleb(pos)
        return self.data[pos:self.data.index(0, pos)].decode("utf-8", "replace")

    def type(self, index):
        return self.string(struct.unpack_from("<I", self.data, self.types + 4 * index)[0])

    def is_default_constructor(self, index):
        _, proto, name = struct.unpack_from("<HHI", self.data, self.methods + 8 * index)
        params, = struct.unpack_from("<I", self.data, self.protos + 12 * proto + 8)
        return params == 0 and self.string(name) == "<init>"

    def registrars(self):
        """ComponentRegistrar を直接実装するクラスと、引数なしのコンストラクタの有無"""
        for i in range(self.class_count):
            cls, _, _, interfaces, _, _, body, _ = struct.unpack_from("<8I", self.data, self.classes + 32 * i)
            if not interfaces:
                continue
            count, = struct.unpack_from("<I", self.data, interfaces)
            names = [self.type(t) for t in struct.unpack_from(f"<{count}H", self.data, interfaces + 4)]
            if REGISTRAR in names:
                yield self.type(cls)[1:-1].replace("/", "."), bool(body) and self.has_default_constructor(body)

    def has_default_constructor(self, pos):
        static_fields, pos = self.uleb(pos)
        instance_fields, pos = self.uleb(pos)
        direct_methods, pos = self.uleb(pos)
        _, pos = self.uleb(pos)
        for _ in range(2 * (static_fields + instance_fields)):
            _, pos = self.uleb(pos)
        method = 0
        for _ in range(direct_methods):
            diff, pos = self.uleb(pos)
            _, pos = self.uleb(pos)
            _, pos = self.uleb(pos)
            method += diff
            if self.is_default_constructor(method):
                return True
        return False


def main():
    found = {}
    with zipfile.ZipFile(sys.argv[1]) as apk:
        for name in apk.namelist():
            if name.startswith("classes") and name.endswith(".dex"):
                found.update(Dex(apk.read(name)).registrars())
    for name, ok in sorted(found.items()):
        print(f"{'OK' if ok else 'NG'} {name}")
    if not found:
        sys.exit("::error::ComponentRegistrar の実装が APK にありません。端末内 AI が動きません（app/proguard-rules.pro を確認）")
    if not all(found.values()):
        sys.exit("::error::ComponentRegistrar のコンストラクタが縮小で消えています。端末内 AI が動きません（app/proguard-rules.pro を確認）")


if __name__ == "__main__":
    main()

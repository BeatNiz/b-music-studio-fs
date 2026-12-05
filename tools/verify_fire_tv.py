"""Verify the packaged Fire TV ABIs, embedded executables and required assets."""
import io
import struct
import sys
import zipfile
from pathlib import Path

ABI = "armeabi-v7a"
EXPECTED = {"libbmspitch.so", "libmidi.so", "liboboe.so", "libc++_shared.so", "libpython.so",
            "libqjs.so", "libffmpeg.so", "libffprobe.so", "libonnxruntime.so",
            "libonnxruntime4j_jni.so"}


EXPECTED.update(['libFLAC.so', 'libfluidsynth.so', 'libogg.so', 'libopus.so', 'libsndfile.so', 'libvorbis.so', 'libvorbisenc.so', 'libjnidispatch.so'])


def elf32(header, name):
    if header[:6] != b"\x7fELF\x01\x01" or struct.unpack_from("<H", header, 18)[0] != 40:
        raise ValueError(f"{name}: se esperaba ELF32 ARM little-endian")


def verify(apk):
    with zipfile.ZipFile(apk) as app:
        if app.testzip() is not None or len(app.namelist()) != len(set(app.namelist())):
            raise ValueError("ZIP con errores o entradas duplicadas")
        native = {n for n in app.namelist() if n.startswith("lib/")}
        if native != {f"lib/{ABI}/{s}" for s in EXPECTED}:
            raise ValueError(f"Bibliotecas inesperadas: {native}")
        for name in native:
            with app.open(name) as entry:
                elf32(entry.read(64), name)
        for name in ("classes.dex", "assets/test_track.wav", "assets/beat_this/beat_this_small0.onnx",
                     "assets/umxhq/bass.onnx", "assets/umxhq/vocals.onnx", "assets/umxhq/drums.onnx"):
            if not app.getinfo(name).file_size:
                raise ValueError(f"Falta contenido: {name}")
        with zipfile.ZipFile(io.BytesIO(app.read("assets/native_audio/engine.zip"))) as engine:
            if engine.testzip() is not None:
                raise ValueError("Motor con errores de CRC")
            count = 0
            for member in engine.namelist():
                with engine.open(member) as stream:
                    header = stream.read(64)
                if header.startswith(b"\x7fELF"):
                    elf32(header, member)
                    count += 1
            if not count:
                raise ValueError("Faltan los componentes ELF del motor")
    print(f"{Path(apk).name}: {len(native)} bibliotecas/ejecutables y {count} ELF internos ARM32 verificados.")


if __name__ == "__main__":
    verify(sys.argv[1])

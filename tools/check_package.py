#!/usr/bin/env python3
"""Dağıtım arşivini açar ve çalıştırıcıyı proje klasörü dışında doğrular."""

import argparse
from contextlib import contextmanager
from pathlib import Path
import platform
import shutil
import subprocess
import tempfile
import zipfile
from typing import Optional


@contextmanager
def installed_launcher(archive: Path, root: Path):
    if archive.suffix == ".zip" and platform.system() == "Windows":
        install = root / "Installed Games"
        install.mkdir()
        with zipfile.ZipFile(archive) as package:
            package.extractall(install)
        game = install / "YuggLord"
        for entry in ("YuggLord.exe", "app/game.jar", "runtime"):
            if not (game / entry).exists():
                raise RuntimeError(f"Missing in Windows package: {entry}")
        yield game / "YuggLord.exe"
    elif archive.suffix == ".dmg" and platform.system() == "Darwin":
        mount = root / "Mounted Image"
        mount.mkdir()
        subprocess.run(["hdiutil", "attach", "-readonly", "-nobrowse", "-mountpoint", str(mount), str(archive)], check=True)
        try:
            app = mount / "YuggLord.app"
            if not (app / "Contents/app/game.jar").is_file():
                raise RuntimeError("Missing app bundle in disk image")
            if (mount / "Applications").readlink() != Path("/Applications"):
                raise RuntimeError("Invalid Applications shortcut in disk image")
            target = root / "Installed Games" / "YuggLord.app"
            subprocess.run(["ditto", str(app), str(target)], check=True)
        finally:
            subprocess.run(["hdiutil", "detach", str(mount)], check=True)
        subprocess.run(["codesign", "--verify", "--deep", "--strict", str(target)], check=True)
        yield target / "Contents/MacOS/YuggLord"
    else:
        raise RuntimeError("Use a Windows ZIP on Windows or a macOS DMG on macOS")


def verify(launcher: Path, root: Path, arch: str, graphics: bool, screenshots: Optional[Path]) -> None:
    output = root / "check output"
    output.mkdir()
    working = root / "empty cwd"
    working.mkdir()
    mode = "--package-graphics-check" if graphics else "--package-check"
    try:
        subprocess.run([str(launcher), mode, str(output)], cwd=working, timeout=90, check=True)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
        failure = output / "failure.log"
        if failure.is_file():
            print(failure.read_text(encoding="utf-8"))
        raise
    status = output / "package-check.txt"
    if not status.is_file() or status.read_text(encoding="utf-8").strip() != f"arch={arch}":
        raise RuntimeError(f"The launcher did not confirm the expected {arch} runtime")
    if graphics:
        if screenshots:
            screenshots.mkdir(parents=True, exist_ok=True)
        png_magic = b"\x89PNG\r\n\x1a\n"
        for name in ("installed-menu.png", "fullscreen-tr.png", "windowed-en.png"):
            with (output / name).open("rb") as image:
                if image.read(len(png_magic)) != png_magic:
                    raise RuntimeError(f"Invalid screenshot: {name}")
            if screenshots:
                shutil.copyfile(output / name, screenshots / name)
        if not (output / "graphics-check.txt").is_file():
            raise RuntimeError("The launcher did not finish the graphics check")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--arch", choices=("arm64", "x64"), required=True)
    parser.add_argument("--graphics", action="store_true", help="requires a desktop session with OpenGL and a display")
    parser.add_argument("--screenshots", type=Path, help="keep the three menu and gameplay images from --graphics")
    args = parser.parse_args()
    if args.screenshots and not args.graphics:
        parser.error("--screenshots requires --graphics")
    archive = args.archive.resolve(strict=True)
    with tempfile.TemporaryDirectory(prefix="yugglord-package-") as folder:
        root = Path(folder)
        with installed_launcher(archive, root) as launcher:
            verify(launcher, root, args.arch, args.graphics, args.screenshots)
    print(f"Verified {archive.name} ({args.arch})" + (" including fullscreen" if args.graphics else ""))


if __name__ == "__main__":
    main()

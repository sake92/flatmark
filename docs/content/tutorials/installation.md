---
title: Installation
description: Install the Flatmark command-line tool
---

# {{page.title}}

Flatmark ships as a native installer for each platform. Each installer bundles its own Java runtime, so you don't need
to install Java separately.

## macOS (Homebrew)

```shell
brew tap sake92/tap
brew install --cask flatmark
```

The cask installs the macOS package for Apple Silicon. It does not work on Linux.

## Debian and Ubuntu

Download the `.deb` package for the latest release and install it:

```shell
VERSION=$(curl -fsSLI -o /dev/null -w '%{url_effective}' https://github.com/sake92/flatmark/releases/latest | sed 's|.*/v||')
curl -fLO "https://github.com/sake92/flatmark/releases/download/v${VERSION}/flatmark_${VERSION}_amd64.deb"
sudo apt install "./flatmark_${VERSION}_amd64.deb"
```

## Windows

Download `flatmark-<version>.0.msi` from the [latest release](https://github.com/sake92/flatmark/releases/latest)
and run it. The installer adds Flatmark to your `PATH`. Open a new terminal afterwards so the change takes effect.

## Verify the installation

```shell
flatmark --version
```

The command prints the installed version.

## First run

On its first build, Flatmark downloads two things and caches them for later builds:

- the default theme, from its Git repository
- a headless Chrome runtime, used to render code highlighting, math, and diagrams at build time

The first build therefore needs network access and takes longer than later builds.

Next, follow the [Quickstart](/tutorials/quickstart.html) to create your first site.

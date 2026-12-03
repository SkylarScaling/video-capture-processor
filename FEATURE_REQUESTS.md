# Feature requests

Ideas for the app that haven't been built. What it already does is described in the [user manual](docs/USER_MANUAL.md).

| ID | Request | Status | Waiting on |
| --- | --- | --- | --- |
| [R1](#r1-game-modes) | Game modes | Needs a definition | A description of what a "mode" is and does |
| [R2](#r2-clip-manager-and-video-review) | Clip manager and video review | Needs a design | What it lists and edits, and a video player library |
| [R3](#r3-obs-plugin) | OBS plugin | Not started | Decisions on its scope, and a first experiment |

**Keeping this file:** add a new request with the next free ID, a row in the table and a section like those below. Record decisions in the request's section as they are made. When a request is built, remove it here and describe the feature in the README and user manual, in the same commit.

---

## R1. Game modes

"Game mode" support for game labels.

**Where it stands:** not defined. The idea is a single line in the older Swing app's to-do list, with no code behind it.

**Questions to answer**

- What is a mode? One possibility is separate labels per mode (ranked, casual), chosen from a game's right-click menu.

---

## R2. Clip manager and video review

A place to manage clips, with support for more video formats and a built-in player for reviewing them.

**Where it stands:** not designed. This is a project of its own, best started as its own task.

**Questions to answer**

- What does the clip manager list, and what can be edited there?
- Which library plays the video? JavaFX's own player handles few formats, and not the MKV or MOV files recorders often make.

**Related:** the app already edits clip labels and writes [LosslessCut projects](docs/USER_MANUAL.md#using-losslesscut).

---

## R3. OBS plugin

A full C++ plugin that puts the app's features directly into OBS.

**Where it stands:** nothing has been built or tried.

### What's involved

| Topic | Detail |
| --- | --- |
| Language | OBS cannot load this Java app, so a plugin means rewriting the features in C++. |
| Interface | A dock built with Qt, added with `obs_frontend_add_dock_by_id`. |
| Starting point | The official [plugin template](https://github.com/obsproject/obs-plugintemplate), built with CMake and, on Windows, Visual Studio 2022. |
| License | The template is GPL-2.0. This repository is public domain. |
| Recording information | The [frontend API](https://docs.obsproject.com/reference-frontend-api) reports recording started, stopped, paused and unpaused, and has `obs_frontend_get_last_recording`. |

The API details were read in December 2026, against OBS 33.0.3.

### Questions to answer

- **Features:** which ones move into the plugin? Mark Clip on an OBS hotkey, Keepers and Clips, games and labels, Cleanup, the clip editor, LosslessCut projects.
- **Relationship to this app:** does the plugin replace it, or work beside it sharing `.clips` files, `SavedGames.xml` and `images/`? If shared, where do those live?
- **Current recording:** how does it get the file name, and the elapsed time across pauses and file splits? Try this first.
- **Home:** does it need its own repository, given the different license?
- **Support:** which OBS versions and operating systems?
- **Safety:** Cleanup must still ask its questions before anything is deleted.

### Lighter alternatives

Considered, and not taken up for now:

- A Lua script providing a Mark Clip hotkey.
- This app connecting to OBS over its websocket.
- This app serving a custom browser dock.

---

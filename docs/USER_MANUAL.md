# Video Capture Processor: User Manual

Video Capture Processor tidies up game recordings. Point it at the folder your recording software writes to. While you play, it marks the moments you want to find again. Afterwards, one click moves the recording to your keepers or clips folder, and another clears out everything you don't want.

![The main window](images/main-window.png)

The screenshots use made-up games and example folders. They show the app's contents without the system's minimize, maximize and close buttons.

## Contents

1. [Getting started](#getting-started)
2. [The main window](#the-main-window)
3. [Recording a session](#recording-a-session)
4. [Marking clips](#marking-clips)
5. [Saving a recording](#saving-a-recording)
6. [Cleaning up](#cleaning-up)
7. [Choosing a game](#choosing-a-game)
8. [Managing games](#managing-games)
9. [Editing clip labels](#editing-clip-labels)
10. [Using LosslessCut](#using-losslesscut)
11. [Settings](#settings)
12. [Window, theme and tray icon](#window-theme-and-tray-icon)
13. [Keyboard shortcuts](#keyboard-shortcuts)
14. [Your data and backups](#your-data-and-backups)
15. [Troubleshooting](#troubleshooting)

## Getting started

To build or package the app, see the [README](../README.md#build-and-run).

The first time you run it:

1. Press the **gear** button at the left of the window (or choose **File > Set Folders...**).
2. Set the three folders:
   - **Capture Folder:** where your recording software saves its recordings.
   - **Keepers Folder:** where recordings you want to keep go.
   - **Clips Folder:** where recordings you want to cut clips from go.
3. Press **Save**.

![The Settings dialog](images/settings.png)

If you use **Mark Clip**, your recorder must name each file after the date and time recording started. See [Capture file names](#capture-file-names).

## The main window

![The main window](images/main-window.png)

| Control | What it does |
| --- | --- |
| **Keepers** (F1) | Moves the newest recording to the Keepers folder. |
| **Filename label** | Text to add to the front of the saved file names. |
| **Clips** (F2) | Moves the newest recording to the Clips folder. |
| **Mark Clip** (F3) | Notes the current moment of the recording in progress. |
| **Clip label** | Text saved with the next mark. |
| **Pencil** (beside the clip label) | Opens the [clip label editor](#editing-clip-labels). |
| **Game button** (large icon) | Shows the selected game. Click it to open or close the game selector. |
| **Gear** | Opens Settings. |
| **Trash can** | [Cleans up](#cleaning-up) the capture folder. |
| **Arrow strip** (right edge) | Opens or closes the game selector. |

The line at the bottom reports what just happened, such as the time of a new mark. While files are being moved or deleted, a progress bar appears there too.

## Recording a session

A typical session goes like this:

1. Pick the game you are about to play in the [game selector](#choosing-a-game) (optional).
2. Start recording in your recording software.
3. When something worth finding again happens, press **Mark Clip**.
4. Stop recording.
5. Press **Keepers** or **Clips** to move the recording out of the capture folder.
6. At the end of the day, press the **trash can** to delete whatever is left.

Keepers, Clips and Mark Clip always work on the **newest file** in the capture folder. Save a recording before you start the next one, or the newer one is picked.

## Marking clips

Press **Mark Clip** (or F3) during a recording. The app works out how far into the recording you are and shows it, for example `Clip marked: 12:34`. To describe the moment, type in the **Clip label** box before pressing the button. The box clears afterwards.

Mark as often as you like. The marks are kept in a small text file, `clips/<recording name>.clips`, one line per mark:

```
4:12 (first blood)
12:34 (triple kill)
27:05
```

When you save the recording, its marks move with it.

### Capture file names

The app finds when a recording started from its file name, so the name (without its extension) must be only the date and time, in one of these forms:

| Setting | Example file name |
| --- | --- |
| OBS | `2024-05-17 20-14-06.mp4` |
| Underscores | `2024_5_17_20_14_6.mp4` |
| Live Gamer Portable | `20240517201406.mp4` |

*Capture file names* in Settings is **Detect automatically** unless you choose one. This only matters for Mark Clip: Keepers, Clips and Cleanup work with any file names.

## Saving a recording

Stop recording, then press **Keepers** (F1) or **Clips** (F2). The app moves the newest file in the capture folder, along with its marks and any other files whose names start with the same name.

### How saved files are named

The selected game's filename label comes first, then whatever you typed in **Filename label**, then the original name. Anything missing is left out.

| Selected game's label | Filename label box | Saved as |
| --- | --- | --- |
| none | empty | `2024-05-17 20-14-06.mp4` |
| none | `ace` | `ace_2024-05-17 20-14-06.mp4` |
| `SD` | `ace` | `SD_ace_2024-05-17 20-14-06.mp4` |

Characters that aren't safe in file names become underscores. The box clears after a successful save.

With **Keep each game's keepers and clips in its own folder** ticked in Settings, a selected game's recordings go into a folder named after the game, inside the Keepers or Clips folder.

### Safety checks

- A file already in the destination is never overwritten: nothing is moved, and you are told.
- On Windows, a recording still open in your recorder is not moved. On Linux the app cannot tell, so stop recording first.
- If a move fails part way, the files already moved are put back.
- Closing the window during a move asks **Close Anyway** or **Cancel**. Closing anyway lets the move finish, but you won't hear whether it worked.

## Cleaning up

The **trash can** button deletes **every file in the capture folder**. The files are deleted **permanently**, not sent to the Recycle Bin, because the point is to free disk space. The app asks first, showing the folder and the number of files:

![Confirming a cleanup](images/cleanup-confirm.png)

If any recordings in the capture folder have clip marks, it then asks what to do with them:

![Choosing what happens to marked recordings](images/cleanup-clips.png)

- **Save Clips First** moves the marked recordings and their marks to the Clips folder, then deletes the rest. If saving any of them fails, nothing is deleted.
- **Delete Everything** deletes them all, marks included.
- **Cancel** does nothing.

Only the marks of recordings that are in the capture folder are deleted. If the app folder is [shared between computers](#sharing-the-app-folder-between-computers), marks made on another computer stay. So do marks whose video you removed yourself; to get rid of those, delete them in the [clip label editor](#editing-clip-labels).

Folders inside the capture folder are left alone, and the app refuses to clean the top level of a drive.

## Choosing a game

Selecting a game is optional. It adds the game's label to saved file names and, if you turned the option on, sorts recordings into per-game folders.

Open the **game selector** with the game button, the arrow strip or **Games > Show Game Selector** (Ctrl+S):

![The game selector, open on the right](images/main-window-selector.png)

- Click a game to select it. It gets a red border, and its name appears above the grid.
- Click the first icon, the **?**, to select no game.
- Right-click a game and choose **Edit...** to change it.
- Press **Manage Games...** to add games or reorder them.

The selector can open on the left, on the right or below the controls: use **Games > Selector Position**.

![The Games menu](images/menu-games.png)

## Managing games

Open the game manager with **Manage Games...** or **Games > Manage Games...** (Ctrl+G). Changes are saved as you make them.

![The game manager](images/game-manager.png)

- **Add Game...** adds a new game.
- **Click a game** to show it in the game selector or hide it. Hidden games are dimmed.
- **Edit...** changes its title, label or icon.
- **Delete** removes it, after asking.

### Sorting

**Sort by** orders the games both here and in the selector:

| Order | Games are listed |
| --- | --- |
| Title | alphabetically |
| Date Added | newest first |
| Recently Used | the game you last saved a recording for comes first (just selecting a game doesn't count) |
| Custom | however you arrange them |

To arrange games, use the **▲** and **▼** buttons, or click the **number** between them and type the position you want. Doing either while another order is chosen asks first, because the order on screen then replaces your custom order.

### Archiving

**Archive** puts a game away without deleting it. It leaves the selector and the list. Tick **Show Archived Games** to see archived games, and press **Unarchive** to bring one back.

### Adding or editing a game

![The game editor](images/game-editor.png)

- **Game Title:** required, and different from every other game's.
- **Filename Label:** optional, added to the front of saved file names. Letters, numbers, dashes, underscores and periods only.
- **Game Icon:** optional. A copy is kept at up to 256×256 pixels. For a sharp icon, pick a picture of at least 128×128 pixels, or 256×256 for the largest copy; a smaller one is not enlarged and can look soft. Icons added before this version were kept at 64×64, so choose the picture again to sharpen one. Choose one in any of these ways:
  - **Browse...** picks an image file from your computer: PNG, JPEG, GIF, BMP or WebP.
  - **Search Online...** shows icons from [SteamGridDB](https://www.steamgriddb.com/).
  - **Find in Browser** opens a Google Images search in your browser. Save a picture, then choose it with **Browse...**.

### Searching for icons online

Online search needs a free API key. Make a SteamGridDB account, copy the key from your [preferences page](https://www.steamgriddb.com/profile/preferences) and paste it into *SteamGridDB key* in Settings. The game's title is sent to SteamGridDB when you search.

![Picking an icon](images/icon-search.png)

If several games match, choose the right one under **Matches**. Hover over an icon to see its size. Click an icon and press **Use This Icon**.

## Editing clip labels

**File > Edit Clip Labels...** (Ctrl+E), or the pencil beside the clip label box, lets you add or change labels after the fact, for example once you've watched a recording back, and delete marks you don't want.

![The clip label editor](images/clip-editor.png)

1. Pick a recording on the left. The list covers recordings not saved yet and those in your Keepers and Clips folders.
2. Type in the boxes beside the marked times.
3. To delete a mark, press **Delete** beside it. It greys out, and **Undo** takes it back.
4. Press **Save**. Deleted marks are removed from the file only now.

Marks can't be added or moved to another time. If you delete every mark of a recording, its marks file is deleted too. If the recording has a LosslessCut project the app wrote and nothing has changed, the project loses those segments as well. If you switch recordings or close the window with unsaved changes, the app asks whether to **Save**, **Discard** or **Cancel**. **Refresh** reads the list again.

## Using LosslessCut

[LosslessCut](https://github.com/mifi/lossless-cut) is a free program that cuts pieces out of a video without re-encoding it. When you save a recording that has marks (including with **Save Clips First**), the app writes a LosslessCut project file, `<video name>-proj.llc`, beside it. Open the video in LosslessCut and there is a segment for each mark, named with its label.

- Each segment **ends at its mark**, since you usually press the button just after the moment, and starts 30 seconds before it. Change the length with *Segment length* in Settings.
- Segments never overlap. A mark soon after another one gets a shorter segment, starting where the previous one ends.
- A mark at 0:00, or at the same second as the one before, becomes a plain marker.
- A new project file gets the same dates as the recording's marks file, so you can sort by date in your file manager. Saving it in LosslessCut changes its modified date.
- The app never overwrites a project file, so your edits in LosslessCut are safe. If you change labels in the app, the project is updated only if nothing else has changed it.
- **Create LosslessCut Project** in the clip label editor makes a project for a saved recording that doesn't have one. To remake one, delete it first.
- If you have set a separate working directory in LosslessCut, it won't find projects beside your videos.

Exports you leave in the capture folder, named the way LosslessCut names them (the video's name, a dash and more), are not mistaken for your newest recording, and are saved along with the video they came from.

## Settings

![The Settings dialog](images/settings.png)

| Setting | What it does |
| --- | --- |
| **Capture / Keepers / Clips Folder** | See [Getting started](#getting-started). |
| **Always On Top** | Keeps the window above other windows. On unless you untick it. |
| **Capture file names** | How your recorder names files. See [Capture file names](#capture-file-names). |
| **Keep each game's keepers and clips in its own folder** | Saves into a folder per game. Off unless you tick it. |
| **Segment length** | Length of LosslessCut segments, in seconds (30 unless changed). |
| **SteamGridDB key** | Needed only for [online icon search](#searching-for-icons-online). |
| **Theme** | Follow the system, light or dark. |

**Save** keeps your changes and **Cancel** discards them.

## Window, theme and tray icon

![The File menu](images/menu-file.png)

- **Theme:** choose **File > Theme**, then **Follow the System**, **Light** or **Dark**.
- **Always On Top:** toggle it from the File menu (Ctrl+A).
- **Resizing:** drag an edge or maximize the window. The buttons keep their size. The app remembers the size, but not the window's position.
- **Title bar:** on screens of 1080p or lower it is shorter, to save room.
- **Tray icon:** click the icon in the notification area to bring the window to the front. Right-click it for **Keepers**, **Clips**, **Mark Clip** and **Exit**. Closing the window quits the app.

The dark theme, with the game selector below:

![The dark theme with the selector below](images/main-window-dark.png)

## Keyboard shortcuts

| Key | Action |
| --- | --- |
| F1 | Keepers |
| F2 | Clips |
| F3 | Mark Clip |
| Ctrl+A | Always On Top (in a text box, selects the text instead) |
| Ctrl+E | Edit Clip Labels |
| Ctrl+S | Show Game Selector |
| Ctrl+G | Manage Games |

These work while the app's main window has the keyboard focus. They are not system-wide hotkeys, so they do nothing while your game is in front.

## Your data and backups

Everything is stored in the folder the app is started from (for a packaged app, its application folder):

| File or folder | Contents |
| --- | --- |
| `CapProcConfig-<computer name>.xml` | Settings, one file for each computer |
| `SavedGames.xml` | Your games |
| `images/` | Game icons |
| `clips/` | Marks for recordings not saved yet |
| `logs/` | Log files |

To back up or move your setup, close the app and copy the first four. A computer with a new name gets new settings, so rename the settings file to match it. If you used the older Swing version of this app, copy its `SavedGames.xml` here and your games appear.

### Sharing the app folder between computers

You can keep the app in a synced folder, such as Google Drive, and run it on more than one computer. Your games, icons and clip marks are shared. Each computer has its own settings, so its window position, folders, theme and so on don't disturb the others. Changing a setting changes it only on that computer.

Older versions kept one `CapProcConfig.xml` for everyone. The first time each computer runs the app, its settings start as a copy of that file, if there is one.

Don't change your games on two computers at once: whichever saves last wins.

## Troubleshooting

| Problem | What to do |
| --- | --- |
| "Locations Not Configured" | Set the capture and destination folders in Settings. |
| "There are no files in the directory" | Check that the Capture Folder is where your recorder saves. |
| "File is still open in another program" | Stop recording, wait for the recorder to finish writing, and try again. |
| "... already exists in ..." | A file with that name is already in the destination. Move or rename it, or type a different filename label. |
| "This clip cannot be marked." | The newest file isn't named as a date and time. See [Capture file names](#capture-file-names). |
| Mark times are wrong | Check that the newest file in the capture folder is the one being recorded, and that the computer's clock hasn't changed since it started. |
| Files could not be deleted during cleanup | They are probably still open in another program. Close it and clean up again. |
| Online icon search fails | Check the SteamGridDB key in Settings and your internet connection. |
| Games or settings seem to be missing | The app was probably started from a different folder. See [Your data and backups](#your-data-and-backups). |

For anything else, look in `logs/CapProc.log`.

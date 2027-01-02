# AeroLauncher

A desktop-style home screen for Android: icons and widgets across several desktops, a taskbar at the bottom and a Start menu for finding apps, all on Aero glass.

<p align="center">
  <img src="docs/images/desktop.webp" width="30%" alt="Desktop with icons, widgets and the taskbar">
  <img src="docs/images/start-menu.webp" width="30%" alt="Start menu with pinned apps, frequent apps and letter keys">
  <img src="docs/images/appearance.webp" width="30%" alt="Glass settings with the Deep sea wallpaper">
</p>

## Features

### Desktop

- Several desktops; swipe sideways to switch. The button next to Start shows them all, so you can add, rename or delete one.
- Pick the default desktop: tap the house on it in that same view. Home goes back to it, and so does a restart. Until you choose, it is the first one.
- Hold an empty spot to add an app, add a widget or arrange things. Drag icons and widgets to a new spot, to another desktop or down to the taskbar.
- Folders: drag an icon onto another one and hold still for a moment until the other icon lights up, then let go. Drop it sooner and the two just swap places. Add more the same way, several at once if you like.
- Tap a folder to open it, tap its name to rename it. Hold an app inside and drag it to change the order, or drag it out of the folder to put it on the desktop, in another folder or on the taskbar. A folder left with one app turns back into an icon.
- Apps can add their own shortcuts to the desktop, such as Password Manager from Chrome or a single device from SmartThings.
- While arranging, hold an item to select several, then drag them together.
- Every widget can be resized. Widgets that have their own settings can be edited after you add them.
- Made a mistake? There is Undo, and while arranging it steps back all the way to where you started.
- Swipe up to open the Start menu, swipe down to open the phone's notifications and quick settings.

<p align="center">
  <img src="docs/images/all-desktops.webp" width="30%" alt="Overview of all desktops">
  <img src="docs/images/arrange.webp" width="30%" alt="Arranging and resizing widgets">
  <img src="docs/images/add-widget.webp" width="30%" alt="Add widget panel">
</p>

### Start menu

- Type a short form: `ytb` finds YouTube, `mb` finds MB Bank.
- No keyboard needed: tap first letters to filter. Letters that lead to no app fade out.
- Letter keys come in ABC or QWERTY order; the key in the bottom-right corner switches between them.
- Searching works like the Windows 7 Start menu: the menu stays the same size, the right column fades away and the results take the full width.
- Pin up to 3 apps to the top of the list, above the ones you use most.
- Newly installed apps glow and are labeled "New" until you first open them, or for 7 days. A dot marks each category that has one. Turn the setting off and on again to clear them all.
- Browse frequent apps or go by category. Hold an app to change its category, pin it or add it to the desktop.
- Sort many apps at once: tap or swipe sideways to select them, then hold and drag the whole stack into a category. Apps the launcher could not place on its own wait in Unsorted. Open it from settings, Search tab.
- Rename any category: in that same panel, tap the category, then the pencil. Leave the name empty to get the original back.

### Taskbar

- Pin up to 2 apps, which always stay put. The 6 most recently opened apps sit to their right with a blue line under them, and scroll sideways.
- Three sizes: small, medium and large.

### Notification counts on icons

- Icons on the desktop, the taskbar and the Start menu show how many notifications are waiting.
- This only works if you allow it. Counting never stores what the notifications say.

<p align="center">
  <img src="docs/images/search.webp" width="30%" alt="Search results after tapping the letter M">
  <img src="docs/images/qwerty-keys.webp" width="30%" alt="Letter keys in QWERTY order, on the Dusk wallpaper">
  <img src="docs/images/notification-counts.webp" width="30%" alt="Notification counts on icons">
</p>

### Notification history

- Reread notifications from the last 7 days, even ones you have dismissed, sorted by day or grouped by app. Tap one to open its app.
- Off until you turn it on: settings, **Desktop** tab, **Keep notification history**. Then tap **Notification history** at the bottom of the Start menu.
- Opening it always asks for your fingerprint, face or screen lock, and it locks again as soon as you leave the launcher.
- The history stays on this phone and is never part of a backup. Turning it off deletes everything. Notifications from Private Space are never kept.

<p align="center">
  <img src="docs/images/notification-history-button.webp" width="30%" alt="Start menu with the Notification history button">
  <img src="docs/images/notification-history.webp" width="30%" alt="Notification history sorted by day">
  <img src="docs/images/notification-history-by-app.webp" width="30%" alt="Notification history grouped by app">
</p>

### Performance widget

- See CPU, GPU, RAM, temperature, network, storage and battery at a glance. Hold an empty spot, add a widget and pick **AeroLauncher** at the top of the list. The larger you make it, the more it shows.
- Tap a reading for its details. CPU, GPU, RAM, temperature and network also show a chart of the last 60 seconds, and so does battery power, both in use and charging. Readings your phone does not share are left out.
- Choose what the widget shows: turn off **Show on widget** in the details of any reading, and the next one takes its place. This applies to every performance widget.
- Colors change as soon as something runs high. A warning sign appears when the CPU or GPU stays busy, RAM is almost full or the phone gets warm.
- When the phone is busy, the details list the apps you opened last, with a shortcut to App info where you can force stop them. The launcher cannot stop other apps itself.

<p align="center">
  <img src="docs/images/performance-widget.webp" width="30%" alt="Performance widget in two sizes on the desktop">
  <img src="docs/images/performance-details.webp" width="30%" alt="CPU details with a busy warning and recently opened apps">
</p>

### Appearance

- Adjust the clarity, blur, shine, spectrum and tint of the glass. Icons keep their original colors or turn to glass.
- Three built-in wallpapers, and you can add as many of your own photos as you like.
- Back up your layout to a file and restore it when you need it.

### Languages

English and Vietnamese. The launcher follows the phone's language; from Android 13 you can also choose a language just for AeroLauncher in the phone's settings.

The app has no network permission, so it cannot send your data anywhere.

## Installation

Requires Android 12 or later. Designed for phones held upright.

1. Download the latest APK from the [Releases](https://github.com/alfrededison/AeroLauncher/releases) page.
2. Open the file to install it. If the phone asks, allow installing apps from this source.
   If Google Play Protect blocks it because the app can read notifications, let Play Protect scan the app and continue.
3. Open AeroLauncher and choose it as your home screen when the phone asks.

**Turning on notification counts:** tap Start, open settings with the button next to the search box, choose the **Desktop** tab, turn on **Show notification counts on icons**, then allow AeroLauncher in the phone's settings.
From Android 13, if the phone says the setting is restricted: open AeroLauncher's **App info**, tap the three dots, choose **Allow restricted settings**, then try again.

**Going back to your old launcher:** phone Settings, Apps, Default apps, Home app.

## Credits

- [Be Vietnam Pro](https://github.com/bettergui/BeVietnamPro) font, [SIL Open Font License 1.1](licenses/BeVietnamPro-OFL.txt).
- [Jetpack Compose and the AndroidX libraries](https://developer.android.com/jetpack/androidx), Apache 2.0 license.

The pictures on this page use sample data and icons. App names belong to their owners.

## License

Copyright (C) 2026 Nguyen Duc Hieu

[GPL-3.0](LICENSE): you may use, modify and share it. If you release a modified version, you must publish its source code under the same license.

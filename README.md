# Contacts

Contacts is the address book of an Android phone. It is a fork of
[Fossify Contacts](https://github.com/FossifyOrg/Contacts), made to look and work as one with
[Escale](https://git.disroot.org/souzaricardo/escale), a launcher,
[Phone](https://git.disroot.org/souzaricardo/phone-android) and
[Messages](https://git.disroot.org/souzaricardo/messages-android). It does not use the network.

<img src="docs/screenshot.png" alt="Contacts: the list, and one contact in the dark theme" width="620">

## Features

- **Contacts, favorites and groups**, from every account on the phone, sorted, filtered and searched as you like.
- **Private contacts**, kept inside this app. If you allow it in the settings, Phone, Messages and Escale's
  search know them too, and no other app does.
- **Every field**: numbers, addresses, birthdays, notes, websites, messengers, a ringtone, a photo.
- **Merging** of duplicates, and import and export as vCard, by hand or on a schedule.
- **Colours and corners** from Escale when it is the launcher, else the phone's dynamic colours.

What differs from Fossify Contacts: the look above, Material Symbols icons, a new icon and name, and no colour
settings, donation pages or rating prompts. Private contacts are shared by certificate, not by package name. The rest
follows its releases.

## Build

```sh
git clone --recurse-submodules https://git.disroot.org/souzaricardo/contacts-android.git
cd contacts-android
mise exec -- gradle assembleDebug
```

`commons/` is [escale-commons](https://git.disroot.org/souzaricardo/escale-commons), a fork of Fossify's shared
library, built together with the app. `fish tools/release.fish` publishes the version in `gradle.properties`,
signed with the key in `~/.secrets/`.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).

## Credits

- [Fossify Contacts and Commons](https://github.com/FossifyOrg) (GPL-3.0) by Naveen Singh and everyone who
  helps: nearly all of this app.
- [Simple Contacts](https://github.com/SimpleMobileTools/Simple-Contacts) (GPL-3.0) by Tibor Kaputa: where
  Fossify's began.
- [Material Symbols](https://github.com/google/material-design-icons) (Apache-2.0): the icons.
- The libraries both use are listed in the app, under About, Third-party licences.

# Handoff: messenger logos on the photo

Branch `duet/messenger-logos`, from `main` at 0.2.1. For Claude Code to review, try on the phone and merge.

## What Ricardo asked

> in contacts when a contact have whatsapp or signal for example, we have the IM name and a rounded square in accent
> color and inside of it the IM logo, this stay in fields of contact, what if instead just put IM logo in right bottom
> of avatar just like call and message stays there

## Finished

- WhatsApp, Signal, Telegram, Viber and Threema are now buttons at the bottom right of the photo, in the same row and
  look as mail, call and text, to the left of them (`setupMessengers` in `ViewContactActivity`).
- When they don't all fit beside the star, the messengers take a row of their own right above. On a 360 dp screen, five
  buttons fit, so WhatsApp and Signal stay in the one row even with mail, call and text.
- A tap opens the same choice as before (message, voice call, video call). A long press says the messenger's name, as the
  other buttons do, and TalkBack reads it.
- The messengers left the "Contact source" group. The other sources (Google, phone storage…) stay there.
- The logos lost their coloured square and are now single-colour symbols of 24 dp (`ic_whatsapp_vector` and so on),
  tinted by the button. The choice of message or call shows the same symbol in the primary colour.

## Chosen on the way

- **One button per messenger.** A person with two WhatsApp numbers has one button, and the choice lists both numbers.
- **The messengers no longer depend on "Contact source"** in "Manage shown contact fields": they are actions now.
- **Tapping the messenger's name used to open its entry for editing.** That is gone with the row. The messenger writes
  that entry itself.
- **Deleting** still warns that every source is deleted. It counted the rows on the screen, so it now looks at the
  merged contacts themselves, and also warns when the source group is hidden.
- With "Merge duplicate contacts" off, only the entry that is open shows its own messenger, as before.

## Checked

- `:app:recordRoborazziDebug`: all 36 screen tests pass, and the pictures that already existed came out the same.
- New pictures, with a made-up contact (`SampleMessengers`), light and dark, roundness 0 and 24: two messengers in the row
  (`messengers_*`), all five in the row above (`messengers_all_*`) and the choice after a tap (`messenger_actions_*`).
- `:app:assembleDebug` builds. **Not done:** a release build (minified), and any run on a phone or emulator. No real
  messenger was opened.

## Ricardo has to test, on the phone

1. A contact with WhatsApp: the logo is beside call and text, and a tap then "Message" opens the right chat.
2. The same for voice and video call, and for Signal.
3. A contact with two WhatsApp numbers: one logo, both numbers in the choice.
4. A contact without a messenger, and one that exists only in WhatsApp: nothing odd in the photo or below it.
5. The logos on a contact with a real photo: readable, and not covering a face too much.

## Not covered

- WhatsApp Business and Signal's forks (Molly) are not recognised, as before.
- Escale and Phone show contacts by their own code. They are not touched.

## Next step

Merge after the test. The README needs no change. Raise the version and publish as usual.

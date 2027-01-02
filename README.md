# Material One

LSPosed module that gives One UI the Pixel (Material 3 Expressive) look. By Quinn O'Brien-Curcie.

Built against SM-F971U, One UI 9.0 / Android 17, build F971USQS3AZIL.

## What 0.41.2 covers

Colors, the notification shade and quick settings, notification cards, the media player, the volume panel, the power menu, the status bar, the lock screen and its clock, Always On Display's clock, the home screen, the app drawer, the search bar under the dock, At a Glance, themed and round app icons, the navigation buttons, the Settings app, blur tint, Google Sans Flex, corners, switches, sliders,
progress bars and loaders, checkboxes, radio buttons, dialogs and pop-up menus, in Settings, SystemUI and One UI
Home. Also the fingerprint and PIN prompt that apps show, and the bar after a screenshot.

New in 0.41.2:

**No more flickering player on the inner screen.** It's now exactly as see-through as One UI's tiles in every frame. Before, it showed for a moment over the home screen when a finger touched
the top of the screen, and faded while the notifications were scrolled.

New in 0.41.1:

**All of quick settings shows on the inner screen.** One UI cuts quick settings off where the notifications start. Side by side those start at the top, so the left half stayed empty until
the next touch. **One player instead of two**: One UI's card among the notifications was hidden, but its list showed it again. The player on the left now comes in and fades with the tiles.

New in 0.41:

**The media player is laid out like a Pixel's**, in the shade and in the full panel: artwork over the whole card, the app's icon in the corner and where it plays
opposite, title and artist with the play button next to them, and one row with back, the bar, forward and the app's own buttons. While a finger is on the bar, the times are where back and
forward were. Colors come from the artwork, or from the wallpaper when there is none.

**Two rows of four tiles above the notifications**, or up to four rows. Wide ones take two places and show their name, small ones take one. They're edited on One UI's own page, *Edit top quick settings*
in Panel settings: a tap makes a tile wide or small, holding it moves it, and there's a minus to take it away and a list to add others. Tiles and
order are One UI's own setting, so they stay with this module off. The full panel is edited as before.

**Side by side on the inner screen.** With the phone open the usual way and *Together* on in One UI's Panel settings, quick settings and the player are on the left and the notifications on the right,
at the same time. Pulling further brings the full panel to the middle.

**The inner lock screen has a Pixel's places, too.** With nothing else there, the large clock is in the middle of the screen, with the date and the weather below it. With
notifications it goes to the middle of the left half, and the cards get the right one, from the top. With the player open it's small in the corner. At a Glance is at the top left.
With the phone on its side it's like the cover screen. With One UI's widgets on the inner lock screen, One UI's own layout stays.

Each of the four can be turned off: *Laid out like a Pixel's*, *Two rows of tiles above notifications* and *Side by side on the inner screen* in the app, and the clock on the Lock screen page.

New in 0.40:

**Google's own numbers.** SystemUI, Pixel Launcher and the framework of a phone with Pixel software, and a recording of it with the same screen, were compared with this
module part by part. Sizes, corners, colors, how see-through things are, and timings now are what they are there. All of it is numbers; no code or artwork
was taken over.

- *Color of the shade*: three layers over a short blur (34dp; One UI's goes three times as far and also darkens). Cards, tiles, header buttons, the app drawer
  and folders follow. In dark mode the sheet is there over the lock screen, too, and cards on the lock screen are solid. *Exactly a Pixel's colors* turns this off: then
  there's more of the wallpaper's color in everything, as before.
- *Quick settings*: 16dp to the edges of the screen, tiles 72dp tall with 8dp between them. A tile that's on is a rounded square and one that's off a pill, whatever its
  size, also in the compact row above the notifications. *Shape shows what's on* turns that off: then wide ones are always square and small ones always pills. Wi-Fi, Bluetooth, mobile data and Do not disturb fill only the box
  behind their icon. The inner screen's narrow columns keep One UI's sizes.
- *Notifications*: 40dp icons, 14sp text, the arrow in a small pill in the corner, 18dp between groups. Below them are three buttons: history (when Android keeps one),
  "Clear all" and notification settings.
- *PIN pad*: see-through keys in dark mode, a quicker press, and a number that grows with it. *Lock screen*: the carrier in the clock's weight.
- *Status bar*: 16dp to the sides, the clock at 14sp. The large clock in quick settings is 36sp.
- *Volume panel*: a slider of 254dp with a 4dp gap. *Media player*: a thinner wave and a taller handle.
- *Home*: page dots in the wallpaper's color, and the long-press menu opens and closes with Google's motion.

New in 0.39.1:

**SystemUI starts again.** 0.39 looked at one of One UI's own switches while SystemUI was still loading. That class can't be looked at that early, and SystemUI doesn't
start without it.

**One crash is enough.** If SystemUI or One UI Home crashes within 90 seconds of starting and this module was involved, it sits out the next start right away. It used to try
three times, and LSPosed switches every module off after two.

**Restart waits when it has to.** LSPosed also counts it as a crash when SystemUI is restarted within its first minute. The button now waits until SystemUI has been running for
90 seconds, and says so.

New in 0.39:

**The large clock, again.** "Large when there's room" stayed off once it had been switched off to try it, through every update after that. It starts on again for
everybody. The Lock screen page now says how large the clock was the last time, and what was in its way if it was small.

**Page dots between the apps and the dock.** One UI hides its own as long as the search bar is on. Now there are some: they come when you swipe, follow
your finger, and go again shortly after, as on a Pixel. *Always show the page dots* keeps them. The dock is about 10dp lower, so there's as much room above the dots as below them,
and as much from the dock to the search bar.

**Animations, measured again** on two recordings of a Pixel at 120 frames a second:

- *The shade*: first home goes out of focus, most of it in the first third of the way. Then the tiles are uncovered from the top edge down, and then
  the notifications, the clock and the battery fade in, while the notifications slide to their place. All of it hangs on one edge that follows your finger.
- *Unlocking to home*: everything fades in together in 440 ms, out of focus for the first 140, and grows the last eighth to its place.
- *The power button* lights up the lock screen from where it is. Everything else that wakes the phone still does that from the bottom.
- *Turning the screen off* starts a little later and then goes faster. This part runs inside Android itself, so it needs one restart of the phone.
- *Home pages* that are let go of slowly take their time, 750 ms. Only thrown ones are faster than One UI's.

New in 0.38:

**The large clock is back.** One UI's row for notification icons is part of the lock screen even when there's nothing in it, and 0.37 took it for
notifications. Now it counts only when there are icons to be seen in it.

**All three of Samsung's notification styles work** (Settings, Lock screen, Notification style). With *Cards* the clock is small while there are any, and
on Always On Display their icons are in a row below the date. With *Icons* and *Dot* the notifications are up in the status bar, so the clock stays
large, on Always On Display, too.

**Notification cards on the lock screen are the ones from the shade**: the same color, light or dark, with the same text colors. One UI makes them see-through there
and picks black or white text by the wallpaper. In dark mode there's a little more color in them than in the shade, since the wallpaper behind them can be anything.

**One style from thin to bold.** Round, Bold and Thin were the same font, so they're one style now, *Default*, with a slider for the thickness. If one of
them was set, it looks the same as before. The slider works for every other style, too, also for Dots, Dial and Stripes, which had none.

**More colors.** There are 19 fixed ones and three from the wallpaper, with two sliders: *Intensity*, from nearly gray to as strong as the screen can show it, and *Shade*, from dark to
light. *Custom* is any color at all, by hand or by its code. It's used exactly as picked, only on Always On Display a very dark one is lighter, or it couldn't be seen.

**What's playing is in At a Glance on the lock screen, too**, not only on Always On Display. It looked as if At a Glance went away with every song.

New in 0.37:

**The lock screen has fixed places on the cover screen, as on a Pixel.** There are four of them: the large clock in the middle, the small one in the
corner when there are notifications, and both of these with At a Glance. The date and the weather are below the large clock and to the right of the
small one, or below it where the time takes too much room. Notifications start where a Pixel has them. All of it was measured on pictures of a screen
with exactly this size. It doesn't matter anymore which clock One UI has or where that was moved. The inner screen still goes by One UI's positions.

**At a Glance is on the lock screen, with everything it has on the home screen**: events, timers and stopwatches, rides, deliveries, directions, scores,
the flashlight, the battery, connected devices, Google's own cards, and what's playing on Always On Display. With more than one, a swipe to the side
goes through them. A tap opens what it's about once the phone is unlocked, and so does one on the date, the weather or the alarm. A swipe in any other
direction unlocks. Where notifications hide their content on the lock screen, an event is just "Event", and rides and the like stay away.

**Twelve styles for the clock, and all of its options are in the app.** Besides Round, Bold, Thin and Wide there are Serif, Poster, Casual, Stripes, Dots,
Shapes, Dial and Words. Color (from the wallpaper, white, or one of eight that stay), weight, size and At a Glance are on the Lock screen page, too, and all of it
works right away, on both screens. Samsung's editor has nothing to do with the clock anymore. Wallpaper and style only keeps the row that leads to this page.

The new styles are drawn for this module. The Pixel's own decorated ones are Google's artwork, so they aren't in here.

New in 0.36:

**A Lock screen page in the app**, the first one under Customize: a picture of the lock screen as it will be, the clock's four styles, the switch for
the large one, the PIN pad and shortcuts, and turning the screen off. A style picked here is for every screen, whatever each of them had. A row
goes straight to One UI's lock screen editor for colors, weight, date and weather, which needs root; without it, Wallpaper and style opens. The
page shows what's really on the lock screen, also when that was picked in One UI's editor. "Status bar and navigation" is a page of its own now,
and "Running now" is one line on the first page as long as all is well.

**The large clock's switch is in Wallpaper and style, too**, in the clock's panel under "Style". It works right away, and turning it on shows the
large clock in the preview for a moment. The first page of Wallpaper and style has a row that goes to Material One's Lock screen page.

**One UI's other choices for the clock count now.** "Show date above clock" moves the date above the Pixel's clock, small or large; until now it was
always below. One UI's second style has two rows, and so has the Pixel's small clock with it. The button for blurred digits is gone while a Pixel
style is picked, since it never did anything for those. It comes back with One UI's own fonts.

New in 0.35:

**The clock's styles are in One UI's own Wallpaper and style.** Its lock screen editor has a row of clock fonts. Round, Bold, Thin and Wide are the
first four in there, with the weight slider and all colors, and the preview is the Pixel's clock. One UI keeps the choice for each screen, as it does
with its own fonts. All of those are still there, and picking one brings back One UI's clock, on that screen and on another one that has had the same
font all along. Until a font is picked, a screen looks as before. The editor shows the small clock, because that's the one that can be moved and resized; the large one is always in the middle.

For this, *Wallpaper and style* has to be ticked for Material One in LSPosed. The first page says so as long as it hasn't been seen, and until then
the style is still picked in Material One. The clocks for two time zones and those with hands or pictures don't have these styles: on them, a
Pixel tile is One UI's first font.

New in 0.34:

**The lock screen clock's color and weight come from One UI's own Wallpaper and style**, for each screen. Every color there works: the presets,
the ones that run into each other, and one of your own. "Automatic" is your wallpaper's color, as before, and the date has the same one now. The
weight slider makes the digits thinner or heavier; where One UI has it to begin with, they are what the style says. The switch for the clock's color
in Material One is gone.

**No second clock on the inner screen.** With "Blur" on for the clock in Wallpaper and style, One UI draws its digits and the date again, past the
place where they were hidden. For the Pixel's clock the blur is off now.

New in 0.33:

**Lock screen clock.** The Pixel's digits take the place of One UI's digital clock, on the lock screen and on Always On Display, where they get
thinner and paler. Two large rows in the middle when nothing is in the way, with the date and the notification icons below. When notifications,
widgets or the open player need the space, it's one small row at the top. Four styles, large or always small; both change
right away. Clocks with hands or pictures stay as they are.

**Fingerprint and PIN prompt.** The sheet that apps show to check that it's you is solid and in your colors, with the app's icon above its name, a
large title and a round fingerprint that turns into an exclamation mark when it isn't recognized. Only the look changes.

**After a screenshot** there's a pill at the bottom left with Share and Edit by name, then One UI's other buttons, and the picture in a frame above
it. Every button does what it did.

The last two are apps of their own, *Biometrics* and *Samsung capture*, and have to be ticked for Material One in LSPosed. The first page says when
one of them hasn't been seen yet. After that they need no restart: they only run when they're needed and get new settings by themselves.

New in 0.32:

**The navigation buttons on the home screen really match light and dark mode now.** 0.31 had the rule, but it asked One UI Home for its code
before Android had finished setting that app up, failed, and left the buttons the old way round. The log now also names each kind of screen the
first time it's in front ("home's screens: ..."), with what the rule makes of it.

**No more "OK" under the arrow on the PIN pad.** One UI's text was see-through, but its shadow was still drawn. The key also has the same color as
delete, and keeps it while the PIN is still too short: only the arrow is faint then. With "Confirm PIN without tapping OK" the key is gone, as on a
Pixel, because One UI never lets you press it.

New in 0.31: **On the home screen the navigation buttons match light and dark mode**: light ones in light mode, dark ones in dark mode. 0.30 had it the
other way round, as in apps. Over the app drawer, an open folder and recents they still stand out from what's behind them. "Stand out on the home
screen", a new switch under Navigation buttons, brings back 0.30's way.

New in 0.30:

**Restarting One UI Home from the app works.** One UI Home did restart, but kept starting with old settings, so the app asked for the next
restart right away. LSPosed lets an app read the module's settings, and that way didn't bring new ones on this phone. Now the app hands them
over itself: while an app runs, and once more right before a restart. Each app keeps them in a file of its own, and whichever copy was changed
last counts. The log says which one that was. While an app is on its way back, the page says "Restarting...".

**Brightness bar like the Pixel's.** The sun is Android 17's, in its three phases (up to 20%, in between, from 80%), at the far end of the empty
part. Once that gets too short, it moves to the end of the filled part, with Google's fade. The compact row and every size of the bar in the full
panel have it. The three dots that One UI has in that place can't be seen any more, but a tap there still opens the brightness page. With
"Show percentage" on, the number can be read on both parts of the bar.

**Swiping sideways between notifications and quick settings**, for One UI's setting where they're separate panels. The old one goes along with
your finger and is gone before the new one comes in from the other side, the way it already is up and down when both are one panel. It's part of
"Animations".

**Navigation buttons in Material You colors**, a new switch, off to begin with. On the home screen the buttons go by light and dark mode now, with
that switch on or off. One UI Home used to go by its wallpaper.

**Search bar background**: your wallpaper's color as before, white, black, white and black by light and dark mode, or a blur with the tint of quick
settings and notifications. The icons and the G follow. This and the buttons' color change right away, without a restart.

New in 0.29: **Tiles no longer run through the clock** when you scroll the quick panel. One UI starts to hide them at three quarters of the clock
row's height, so the date and the tiles under it were on top of each other. Now they're gone just below that row. The volume and brightness pages
and the tile box do the same with their titles.

The app doesn't ask for a restart of the phone any more when the part inside Android is the same as before. When it does need one, a soft reboot is
enough.

New in 0.28: **Turning the screen off** like a Pixel. The dark comes down from the top and the last light goes out at the bottom, the reverse of how
the screen comes on. It has a switch of its own next to Animations.

This part doesn't run in SystemUI but in Android itself, so it needs *System Framework* ticked for Material One in LSPosed, and then a restart of the
phone (a soft reboot is enough). The app's first page says whether it's running. Without it everything else works as before and the screen turns off One UI's way.

Also fixed, both in *closing an app*: the blurred wallpaper had a sharp edge around it for a moment, because the blur shrank together with home, and
the first frames were still sharp after all.

New in 0.27: four things in the animations that a recording of 0.26 showed.

- *What's behind the shade* goes out of focus as you pull. One UI had a strong blur from the start and faded it in like frosted glass, so sharp
  icons kept shining through until the shade was nearly open. Now the blur is all there after a fifth of the way, at 10 pixels, and only grows.
  Fully open it's One UI's own.
- *Notifications* come down with the tiles. One UI kept them back until two fifths of the way and then had them jump out from three quarters of
  their size.
- *The row with the battery and the network's name* comes down with everything else. The clock and the settings button used to slide across it.
- *Closing an app* starts from a blurred home. It used to be sharp for the first few frames, before One UI's animation begins, and came back into
  focus so fast that you hardly saw it. That takes 300 ms now.

New in 0.26: **Animations**, with their own switch under "Status bar and navigation". The numbers are from recordings of a Pixel.

- *Opening an app*: the window follows Android's "emphasized" curve in 500 ms (as good as there after 200) instead of rushing off and crawling the
  last bit for 650. Home stays where it is at its own size, goes out of focus by 9dp and a quarter darker. One UI shrank it, faded it out and
  stretched the wallpaper by 30%.
- *Closing an app*: home comes back into focus while it grows the last 15% to full size, and is fully there after 200 ms.
- *Home pages* settle in four fifths of the time.
- *Unlocking to home*: the dock appears first, then each row above it, all within a third of a second. One UI had everything jump out from 72%
  of its size at once.
- *The shade* comes down with your finger, 80dp in all, and goes back up when it closes. One UI faded everything in place.
- *Waking up* lights the lock screen from the bottom of the screen up instead of in a circle from the middle.

Turning the screen off is still One UI's. Unless the Always On Display shows the wallpaper, that isn't drawn by SystemUI but by the system
framework, which this module doesn't touch.

**Live notifications**: a live card next to the music player keeps its round corners and the usual space. One UI counts the player as a live card
too, so 0.25 joined them. The pills are one solid color without One UI's shadow showing through, with as much room under them as at their sides.

New in 0.25: **the volume panel is solid and has a Pixel's proportions**, measured on pictures of one: 60dp wide, 10dp around everything, a 248dp
slider. In dark mode the card is near black and the empty part of the slider is 13% of the accent on it. The icon is at the top, on the empty part
while there's room and under the handle after that. The handle goes all the way down. There's a button for live captions when the phone has them.

**Brightness and volume bars don't lose their end any more.** The empty part used to go at once when it got shorter than its own corners, about 8%
before the top. Now it shrinks until nothing is left. It's also solid, so apps don't show through it while the panel steps aside for the bar.

**Live notifications** (flashlight, timers, recordings, deliveries) are cards like the others: same color instead of blur with a cloud of the app's
color, same corners, and pills for buttons, as in Android 17. Neighbors join. Small symbols in notifications sit on circles instead of Samsung's
squircles. When a group's panel opens after holding it, the card's color stays until the panel covers it.

At a Glance shows screen recordings again.

New in 0.24: **At a Glance has a Pixel's own size and distances**, measured on pictures of a Pixel phone and a Pixel Fold: an 18sp title, a 14sp line
29dp under it, a 20dp icon, and words that start 24.5dp from the side of the cover screen and 38dp from the side of the inner one, wherever One
UI's page begins. That's about a quarter bigger outside than in 0.23. The weather is only on the card with the date. Samsung's screen recorder
no longer gets a card (it's back in 0.25).

**Holding a notification** is animated. One UI only turned the card gray and then wiped a white panel with other corners over it. Now a ripple in
the card's own color grows from your finger, and the panel behind the card has the card's color and corners, with its icon, name and buttons
coming in one after another. Part of the **Notification cards** switch.

New in 0.23: **At a Glance has Lawnchair's size and distances, and its cards can be swiped.** Text, icons and gaps keep a Pixel's proportions and
get smaller with the row, which makes them about a third smaller on the cover screen. The words start at the edge of the page instead of in line
with the icons. With more than one card there are dots under the words, the current one twice as long.

Swiping never worked on the phone before: One UI's pages start to move after the same distance as the cards did, and they're asked first. Now
the cards keep the finger until it's clear where it goes. Up, down, and past the last card it's still the home screen's.

New cards: **Battery**, while it charges, with the time until it's full, and when it's down to 15%. **Now playing**, the song and who it's by, with
a tap to open the player. Both have a switch. A new card in front slides in from below. The Customize menu is smaller.

New in 0.22: two of the Pixel's long-press menus. Holding At a Glance's words shows **Customize**, which opens the choice of cards. Next to the
words the row is still empty wallpaper to One UI, so holding there opens its edit mode as always. Holding a suggested app at the top of the
drawer shows the app's own shortcuts, **App info** and **Don't suggest app**. An app that's hidden this way stays hidden after a restart, and
the same menu has a row that brings all hidden ones back.

The log now says where At a Glance is on each screen, whether Google's card has anything to show, and whether themed icons are on.

New in 0.21:

**At a Glance is part of the home screen.** It's no longer a widget. It lies in the first row of the home page: the whole row on the cover screen,
as many cells as it needs on the inner one (four of eight, or three of five upright). That row stays free for it. What was there when the module
starts gets moved by One UI Home itself to the next free place, first on the same page and then on another. Nothing gets deleted. Icons and
widgets can't be dropped, pushed or stretched into the row.

It shows what Samsung's own apps know. Weather: temperature, picture and the line under it ("Rain likely tonight") from Samsung Weather, with
the place and unit set there. Calendar: events from Samsung Calendar. A tap opens that app. The other cards are the next alarm, timers and live
notifications (rides, deliveries, directions, scores), the flashlight, Bluetooth batteries, and Google's own At a Glance when the Google app has
something beyond date and weather. Each has a switch that works without a restart.

The app needs no calendar, location or internet access any more, and has no weather service of its own.

**Themed app icons follow One UI's own setting.** While its color palette is on for app icons, every app in One UI Home gets one: the app's own
one-color logo when it has one, otherwise one worked out from its icon. While it's off, nothing is themed. New colors and dark mode redraw them.
The G in Google's search bar goes along. Photos in shortcuts are left alone. The separate switch in the app is gone.

**Navigation buttons.** Android's triangle, circle and square, in SystemUI and in One UI Home's taskbar, in whatever order One UI's settings say.
The module's own order is gone.

With navigation buttons on, the toolbar in edit mode sits a little lower, away from the page dots.

New in 0.19: an app keeps the module it started with, so after an update One UI Home could go on with the old one for days. One UI Home and
Settings now start over by themselves a few seconds after an update, Settings only while nobody is looking at it. SystemUI waits for a
button, since the screen goes black for a moment. The app asks all three what they're really running and says which one is behind, also after
a switch was changed.

The app's switches are in six groups by the place where you'd see what they do, each on its own page, with a page for troubleshooting.
Restarting is one button that only does what's needed.

Less work: colors are kept instead of being read from Android each time something is drawn, and resource names are looked up once. On every
frame of the home screen the module searched One UI Home's names for the page dots and made a line for the log; now it compares a few
numbers. The open drawer gets a full look after a layout or every 100 ms instead of on every frame. Folding, rotating and dark mode no longer
rebuild the resource table. Counting the values for the log happens in the background. The log says how long each app took to get ready.

Fixed in 0.19: the floating toolbar in edit mode would have reached up to the page dots on the cover screen. The button that goes back to the
top of a long list was white and grey.

New in 0.18: what One UI Home shows after a long press on the wallpaper. Wallpaper, Themes, Widgets and Settings sit on a floating toolbar
in the wallpaper's color with Material icons, pages are tinted cards, and the home, delete and plus buttons are tonal circles. The list of
widgets is a tinted sheet instead of a white one. All of it has a light and a dark version and belongs to the **Home screen** switch.
In the power menu, the card no longer disappears when One UI asks to confirm: it shrinks around the button you tapped.

Fixed in 0.18: pop-up titles had One UI's tight spacing on the inner screen, where One UI has a second value for large screens.

New in 0.17: in light mode the notification shade and quick settings are a light sheet too, in the app drawer's color and strength, with dark
text and icons on it. That includes a pull from the lock screen, but not the PIN pad behind it. Cards and tiles that are off are a paler tint
of the wallpaper color, so they stand out from the sheet. Dark mode looks as it did. It takes both **Shade and quick settings** and **Quick
panel layout**; with either one off the panel stays dark in both modes, because One UI's own parts are white there.

On the inner screen the home search bar is about twice as wide, and the dock's icons are spread over the same width. With a grid of eight
columns both line up with the second and the seventh. More than eight icons sit as close as One UI has them. The app drawer has some of the
home screen's blur on its left and right there, and its search bar lines up with the icons. The number of columns is still yours; with more
than nine the sheet gets wider again, so they don't get too tight.

New in 0.16.1: the drawer's sheet is see-through, with the tint and strength of the quick settings panel over One UI's blur: pale in light
mode, dark in dark mode. "Tint strength" changes both. The drawer's search bar is as wide as the sheet, with the menu button inside it, and
apps fade out under it instead of being cut off. On the cover screen Google's search bar is now below the dock. In 0.16 it was above it.

New in 0.16: **App drawer** and **Search bar under the dock**, each with its own switch.

The drawer is a rounded sheet that slides up under the status bar. The search bar is a pill on top with the microphone and menu button in
it, and it stays put while the list scrolls. Below it are suggested apps, one for each column up to eight, a short line, then One UI's
own A to Z list with folders, dragging and the letter scroller. On the inner screen the search bar lines up with the columns of apps.
Suggestions come from Android's usage record for the last week, which One UI Home may already read; they're worked out on the phone,
counted again when you come back to the home screen, and never change while the drawer is open. Only One UI's A to Z list gets this. With
pages of apps, or the sideways search bar, One UI's drawer stays as it is. Search still opens Samsung's Finder.

One UI places these views through data binding, in classes with scrambled names. The module leaves those alone and corrects the views by id
right before a frame is drawn (`hook/Drawer.java`). If a view is missing, One UI's drawer comes back.

One UI 9 has its own search bar under the dock, with Google's search widget in it. The module turns it on through One UI's own setting, once,
so Home screen settings > Show search on Home screen can still turn it off. Then it replaces the glass with a plain pill and tells Google's
widget how light that pill is, which is what the widget picks its icon colors from. Switching this off in the module turns the bar off again,
if the module had turned it on.

One UI stacks the home screen as grid, search bar, dock. The module gives the dock's area the height of the bar's as well, with the extra room
at the bottom, takes the bar's room away from the grid, and puts the bar at the bottom edge (`hook/DockHooks.java`). Icons, widgets and the
grid stay where they were. The page dots move into the gap above the dock. In landscape and on the inner screen One UI's order stays: there
the dock is at the side, or is the taskbar.

New in 0.15: **Settings app**. Every list is split into separate rows with Google's shape: 2dp gaps, 4dp corners inside a group and
20dp at its ends. One UI's lines are gone, and a gap only appears where One UI had one. The gap is painted over the rows in the page's color,
the way One UI rounds its own cards, so nothing moves and touch areas stay the same. The main page has Google's 40dp icons, a dark symbol on a pale
circle, in the colors Google ships inside Settings; what Google makes grey follows the wallpaper. Rows that other apps add are recolored,
and logos are left alone. The second line under each title is One UI's own text, which One UI 9 has but hides. Headings use the accent, notes
under cards don't, and page and cards take a visible tint in light and dark. Not changed: the large page titles, the search pill's place,
and the plain list beside a page on the inner screen.

Fixed in 0.14.1: One UI Home kept some old square icons in its storage. They're now rounded as they're read, whether or not One UI Home
thinks they're up to date. An open folder showed a gray blur, because One UI lays a blurred picture over its own background; the color
now goes on the layer above it, and a color picked for a folder still wins. When an icon theme's folder picture is empty, folders with a
color get the module's circle. New switch, off at first: "Circle behind every folder", for folders with a see-through background.

New in 0.14: **Round app icons** in One UI Home, SystemUI and Settings. Android's own icon mask becomes a circle, and icons that arrive
as finished pictures (One UI's plates for old icons, icon packs, Theme Park themes) are cut down to one. A logo without a plate keeps its
shape, and so do work profile icons with a badge. One UI Home saves its icons together with the name of the icon theme; the module adds a mark
to that name, so all of them are redrawn once after this is switched on, and once more after it's switched off.
The app has a "Restart everything" button, and every log line says which version wrote it.

New in 0.13: **Home screen**. Closed folders are tonal circles with four big icons (One UI's default only: a grid picked in Good
Lock's Home Up, and any folder color you picked, are kept). The page you're on is a pill among dots, open folders and the long-press
menu are wallpaper-colored cards, and the menu has Material icons. As on a Pixel, Remove is an X and Uninstall is the trash can. The app
drawer's search bar, "Close all" in recents, corners of recent apps, notification counts and the floating taskbar follow the wallpaper.
The log says "home folder on screen" and "open folder on screen" the first time each is drawn.
Everything here is drawing only: One UI's saved layout is never written to.

Fixed in 0.12.2: SystemUI could crash when the shade was open and Wi-Fi or mobile data was moving. A Pixel has no data arrows, so
the module gave One UI an empty picture with no size, and the shade divides an icon's width by its height. The empty picture now
has a size, and every status icon is tested through One UI's own sizing code.

Fixed in 0.12.1: the number keys on the PIN pad lost their fill on a real phone. One UI turns on live blur for each key right
after styling it, and on a Galaxy that blur replaces the view's background. The pad is now dressed after the blur, keeps its keys
while it closes, and is checked again a frame later. The first time it opens after a restart, the log lists what each key is wearing
("PIN pad on screen, ... PadKey@255"), since that screen can't be captured. The fingerprint message pill has wallpaper colors.

New in 0.12: **Lock screen** gives the PIN pad opaque tonal keys that square off and light up under your finger, larger
numbers, a filled backspace and enter, and Google's shapes instead of dots. A shape depends only on its place in the row, never
on the digit. Shortcuts sit on a tonal circle and light up when they're on, and the lock icon is Material's. SIM PIN screens
use the same pad. The clock and the always-on display belong to other apps and are unchanged, and so are the pattern and password screens.
A theme with its own number pictures keeps them.

Fixed in 0.12: on a real phone the VPN key in the status bar stayed One UI's. Icons are now checked once more right before they
go on screen, and the log lists each one ("status bar icon vpn: ...").

New in 0.11: **Status bar** has Google's signal, Wi-Fi, network label and battery, on the home screen, the lock screen and at the
top of the shade. All of that artwork is already inside One UI's SystemUI, unused; the module points One UI's names at it.
Signal keeps five bars where One UI shows five. Mobile signal comes before Wi-Fi. The battery is green while charging, yellow
while saving and red from 20% down, and One UI still decides what it says. The other icons are Material Symbols. The little
traffic arrows are gone, as on a Pixel. One UI's own icons stay for dual SIM bars and for carrier labels like 5G UC and UW,
and choosing a number without a battery in Samsung's settings still works. It replaces modules that only swap these icons.

New in 0.10: **Power menu** puts the buttons on a card, as on a Pixel, with Google's 24dp padding and 28dp corners. The card
and buttons have a light and a dark version. (Until 0.18 it faded away when One UI asked to confirm.)

Fixed in 0.10: the media player's times disappeared on the cover screen, because One UI thought they wouldn't fit in 0.9's
shorter rows. A hook for the tile box also ran on a second function of the same shape and filled the log with errors.

New in 0.9: a tile's shape follows its size. Wide tiles are always rounded squares and one-cell tiles are always pills, 1.24
times as wide as they're tall, as on a Pixel; color alone says what's on. One UI makes one-cell tiles exactly square, so
their side margins are removed and rows in the full panel are about 10% shorter. Tiles inside a tile box are pills too,
and tiles in the compact row stay round when they're on. Unavailable tiles in a tile box take the palette's color.

New in 0.8: tiles in the full quick panel fill their whole space, as on a Pixel: a pill when off, a filled rounded square
when on. Wi-Fi and other wide tiles fill completely; Bluetooth fills only its icon. Tiles, the brightness and volume bars
and notification cards have a light and a dark version. In light mode they're pale with dark text; in dark mode, tiles
that are off and cards are darker than the panel behind them. With **Quick panel layout** off, One UI's own white tile icons
stay on dark tiles in both modes.

Fixed in 0.8: the power menu's buttons were solid black. One UI hides the pressed layer of a button by tinting it clear, and
the drawable 0.7 put there ignored tints.

New in 0.7: **Volume panel** puts the slider on a card the way a Pixel does, with a sound mode button above it and "more"
below. The slider has Google's track, gap and handle, and the handle gets thinner under your finger instead of the whole
panel growing. The larger panel has the same sliders on a card in the palette's color. **Power menu** has Google's icons on
buttons in the wallpaper's accent, with only emergency in red, and they square off when pressed.

Fixed in 0.6.1: notification cards are brighter and take a visible tint from the wallpaper palette in light mode, and the
footer buttons are colored to match. The pale box under grouped notifications is gone. The play and pause icon is dark on
its button, and the player above notifications has the same button as the one in quick settings. Players one row tall get
it too. A brightness or volume bar shrunk to one square shows its level across the whole square, and a nearly full bar
no longer has a sliver of track past the handle.

New in 0.6: **Notification cards** groups neighbors into blocks, 2dp apart with 4dp corners between them and 28dp at the
ends. A closed group no longer shows the edge of a second card. Live activities, pop-ups and open groups stand on their
own. **Media player** gives the player Google's wavy progress bar and one filled play button, a circle when paused and
a rounded square while playing, in a pale tone of the artwork's color.

Fixed in 0.6: wide tiles that are on no longer have bitten-off corners, and the brightness and volume bars in the full
panel keep One UI's 1dp margin.

Fixed in 0.5.1: the full quick panel. Kotlin puts hyphens in some method names, dex2jar shows them as underscores, and
0.5 used the underscores, so its lookups failed on a real phone. Lookups now go through `hook/Calls.java`, which reports a
name it can't find, and tiles, bars and header are hooked separately.

New in 0.5: **Quick panel layout**, for the compact row and the full panel. Tiles are rounded squares when on and
circles when off, and change shape as you tap. Wide tiles fill with color when on; if the label opens a page, only
the icon fills, as on a Pixel. Brightness and volume get the Pixel track, gap and handle. The clock is larger, the date
quieter, and header buttons sit in tonal circles.

Fixed in 0.4: the shade tint now shows. One UI hides its background layer and makes notification cards transparent
while blur is on, so 0.3 was coloring things nobody could see. Active tiles get dark icons, the brightness and volume
bars and the footer buttons take the palette, and the unselected radio ring in Panel settings is readable.

From 0.3: **Shade and quick settings** puts wallpaper color over One UI's own blur, on notification cards and on
quick settings tiles, with a strength slider. It doesn't need SamsungBlurEverywhere. If that module is also on, this
one leaves the panel background to it, except in light mode since 0.17: there the light sheet has to be on top, or its dark text
couldn't be read.

Fixed in 0.2.1: a theme refresh no longer wipes the colors and shapes when LSPosed's resource hooks are active, and
dialog corners and title spacing take on every screen size. The LSPosed log says how many values are in place in
each app ("181 of 181 values in place").

## How it works

**At a Glance** (`glance/`, `hook/GlanceHooks.java`, `hook/GlanceRow.java`). `GlanceHooks` adds a view to the home page's own container
(`WorkspaceCellLayoutContainer`), after the grid and with margins that put it exactly over the first row without moving anything, so it scrolls,
scales and fades with the page. `GlanceRow` keeps the cells free: every method of the page's model that looks for a free cell on that page hears
that they're taken (`bi.g`, `bi.h`, `WorkspaceViewModel.N0/O1/c0/a1`), a drag's target next to the row moves out of it (`WorkspaceCellLayout.f0`),
and pushing icons out of the way counts as failed when one would end up in it (`ai.x0.k`). While a page loads, `WorkspaceViewModel.k1` checks each
item for another one in the same cells; items in the row get that answer too, and One UI's own `U` then finds and saves another place. The short
names are only right for this One UI Home. If any of them looks different, none of this is hooked and there's no At a Glance.

`Feed` runs in One UI Home and makes the cards. A second one runs in SystemUI for the lock screen, with `Feed.Lock` for what's different there. `Guest` holds another app's widget out of sight: `Weather` reads Samsung Weather's big widget by
where things are in it, since it has no other way to share the weather, and `Google` gives the Google app's own widget a page when it has more in
it than date and temperature. One UI Home may not read the calendar, but SystemUI may, so `Agenda` runs there and answers an ordered broadcast
that only a holder of `BIND_APPWIDGET` can send. `GlanceProvider` in the app says which cards are on. Nothing is looked up while it can't be seen.

**Themed icons** (`hook/ThemedHooks.java`, `draw/ThemedIcon.java`). `Settings.Global.colortheme_app_icon` is One UI's own switch, read each
time an icon is made; One UI Home clears its icons itself when it changes. While it's 1, every `semGet…ForIconTray` method returns the themed icon instead. Without a
one-color logo, the background is the icon's back layer, or a plane fitted through the pixels around the edge of a finished picture; the logo is
what differs from it, in Oklab, on the side (lighter or darker) that covers more. The palette's colors are part of the note One UI Home saves with
each icon, and its own "clear icon cache" runs once more after the new colors have arrived.

**Navigation buttons** (`draw/NavMark.java`). The artwork is swapped by resource name. The order is One UI's. Their color is looked up while they're
drawn, so the switch for it works right away. SystemUI paints the dark or the light set, whichever the app on screen asks for. `hook/HomeBars.java`
asks for One UI Home and corrects One UI Home's own requests. Each of its screens reports to one method (`WhiteBgColorUpdater`) when it comes to the
front, and says whether the wallpaper is right behind the bars. Only then do the buttons match the mode. This is for its own screens and only the
buttons, not the status bar.

- `core/Overrides.java` lists every Samsung resource that gets a new value, by name. At app start they're written
  into a small resource table (`core/Table.java`) and laid over the app with Android's own `ResourcesLoader`.
- Blur tints are see-through, which a table can't express as a palette reference, so they're written as plain colors
  and `ResourceHooks` swaps in a new table when the palette changes.
- `hook/ShadeHooks.java` shows and recolors One UI's own layer behind the shade (in dark mode over the lock screen only with *Exactly a Pixel's colors*), fills
  notification cards, and sets the color behind tiles. One UI keeps control of fading, the lock screen, battery saver
  and Reduce transparency. On the lock screen the cards' text would go by the wallpaper (`NotificationColorPicker.isNeedToInvert`), which is off, since
  they are filled there, too. The LSPosed log says "shade background on screen" and "notification card filled" the first time each one is really drawn.
- `hook/LightPanel.java` turns the shade's text and icons dark in light mode. One UI writes on its panel in white, and has no second color for
  light mode. Most of those whites are color resources and are in `core/Overrides.java` (`onPaper`). The class does the rest: the status icons at
  the top, views that read their color only once, and whites written into the Compose code. For those it knows which functions have one, and
  only changes near-whites that come from inside them. Compose is also told to compare these colors again, or it wouldn't redraw them when dark
  mode comes on. A player without artwork keeps a dark box, since its text is always white. The log says "quick panel text on a light sheet".
- `hook/PanelHooks.java` reshapes quick settings. The compact row is ordinary views and gets new drawables. The full
  panel is Compose, where almost everything goes through `BoxWithOutline` (tiles, icons, bar containers) and
  `drawBidirectionalBar...` (bars), so those two are hooked. Compiler-numbered classes are found by the types of their
  fields, not by number. Small tiles don't redraw when the theme changes, so a Compose state of ours is bumped for them.
- `draw/Sun.java` is the sun on the brightness bar, drawn along with the bar. One UI's own is an animation that keeps running without a color. In the
  full panel, brightness and volume are the same function, so a brightness bar is recognized by coming with that animation. While the sun moves from
  one part to the other, a Compose number that the bar reads is counted up, or Compose wouldn't draw it again.
  Compose runs a function again with the values it was given, ours included, and marks that with the lowest bit of its second to last number. Anything that's added
  rather than set has to look at that.
- `hook/PanelSizes.java` sets the full panel's proportions by changing numbers One UI's grid works with: the cell's height,
  a one-cell tile's margins, and the width of icons in a tile box. Moving, resizing and folding still run One UI's own code.
  The tray of unused tiles keeps its size. The log says "quick panel rows" and "quick panel cell" with the numbers.
- `hook/NotificationHooks.java` groups notification cards. One UI still has Android's code for this: each card keeps a
  list of reasons to be rounded and uses the largest, and One UI adds two permanent ones. Those are turned down and
  one of ours is added, so swiping and pop-ups keep working as they did. Sizes and gaps are resources in `Overrides`.
  Each card's blur is a separate patch on the screen, so the hidden second card of a closed group has its patch turned off.
- `hook/HoldHooks.java` animates holding a notification. One UI's gray comes from the card's background drawable, so its tint is set to nothing
  and `draw/Ripple.java` is painted over the background instead, clipped to the card's shape. The panel opens with
  `ViewAnimationUtils.createCircularReveal`; the animator it returns is wrapped in one that also moves the panel's parts, and One UI goes on
  using it as before. Opening, closing and what the buttons do are still One UI's.
- `hook/LiveHooks.java` does live notifications. One UI builds them in its own process from its own layouts, so the buttons are found by id each
  time the content changes. The cloud of color comes from one method, which is skipped. The card's color is in `ShadeHooks.cardColor`. The circles
  are drawables swapped by name in `ResourceHooks`; two of them are Android's, not SystemUI's.
- `draw/Player.java` is the media player, an ordinary view with Google's sizes. `hook/PlayerHooks.java` reads what One UI knows about the song (`MediaData`) and puts it in
  both players: over the views of the one in the shade (`SecMediaControlPanel`), and as an `AndroidView` in the full panel's Compose one. Buttons call what One UI's would have.
- `core/TopPlan.java` says which tiles are wide and where they go, `hook/TopTiles.java` lays out One UI's compact row that way, `draw/TopTile.java` draws them, and
  `draw/TileEditor.java` is the editor that `hook/TopEditor.java` puts on One UI's page. Which ones are wide is one of the phone's settings, `materialone_wide_tiles`.
- `hook/InnerShade.java` moves the two halves of the shade apart on the inner screen. One UI has one helper that moves both to where the finger is
  (`SecTabletHorizontalPanelPositionHelper`), and that's where this comes in.
- `hook/MediaHooks.java` redraws the progress bar, a view every player in SystemUI shares, and restyles the Compose
  buttons in quick settings and the ordinary ones in the older player. Lottie icons ignore color filters, so
  `draw/Tinted.java` filters a layer around them. `core/Tone.java` makes the pale tone from the color One UI picks from the artwork.
- `hook/VolumeHooks.java` moves One UI's own slider, icon and "more" button onto a card and adds the sound mode button. One
  UI closes the panel on any tap it doesn't recognize, so our buttons take their touches first and send the same "still in
  use" message One UI does. Live captions are One UI's own: the button sends what the one in the large panel does. One UI's call
  for blur behind the slider is dropped. Its icon is moved while the slider draws, and colored through a layer while it's on the empty part. The
  always-on display's slider keeps its layout. The log says "volume panel on screen" and "volume slider on screen".
- `draw/PowerIcons.java` draws the power menu's buttons and `hook/PowerCard.java` the card behind them. The code that lays
  the menu out is in Android's framework, not in SystemUI, so the card is a background that looks where the buttons are
  before every frame. `hook/PowerHooks.java` writes the menu's layout to the log once, and once more for the confirm step.
- `draw/StatusIcons.java` maps One UI's status icons to Google's, and `hook/StatusBarHooks.java` puts mobile before Wi-Fi and
  paints the battery. The battery's painting code only gets a finished bitmap of its mark, so `draw/BatteryPill.java` hides
  which mark it is in one corner pixel. The log says "status bar battery painted" the first time that runs.
- `hook/LockHooks.java` repaints the PIN pad after One UI has styled it. Keys keep One UI's click listeners. For the PIN shapes,
  the size of each dot is set to 0 while One UI draws and put back right after, so all that's left for it is the digit it can show
  for a moment. Nothing reads what's typed. One UI keeps a circle of live blur behind each key, which the keys cover.
  One UI tells by how see-through the OK key is that the PIN is too short to send. That key stays solid now, so a hook on its click listener
  does that check instead, and without the hook the key stays as One UI draws it.
- `hook/SettingsHooks.java` takes the line out of One UI's list painting and puts `draw/Seams.java` in its place, dresses the main
  page's rows after One UI has filled them, and asks each row's controller for the second line One UI keeps to itself. The four that One UI marks
  as slow are worked out off the main thread. Cards in Settings are see-through, so their color is the window's.
- `hook/Drawer.java` lays out the app drawer, `hook/DrawerHooks.java` tells it when One UI moves it, and `hook/SuggestedRow.java` is the row on
  top. The row lies over a gap above the list's first line and passes its touches on to the list, so scrolling from it works. The log says
  "app drawer on screen" with the places it ended up with. One UI has a blur effect on the list's direct parent, so the fade under the search bar
  is on the one above that.
- `hook/InnerDock.java` sets the width of the search bar and the room for each dock icon on the inner screen. One UI measures its dock in two
  scrambled classes, so it checks both before it touches them. The log says how many icons, how far apart, and how wide the bar is. The drawer's
  side margins come from `DrawerHooks.sides`: One UI works out columns, icons and drags from one number, so only that one changes.
- `hook/SearchHooks.java` handles the search bar under the dock. The log says "home search bar" when it's turned on and once it's on screen. For
  another background it paints the pill again and gives One UI the same description of the bar once more, which makes it tell Google's widget the new
  brightness and icon color. `hook/Glass.java` is Samsung's live blur, set up like the shade's. It doesn't fade with the view it's behind, so it's told
  how much of the bar can be seen before each frame.
- `hook/SafetyStop.java` counts crashes and starts that didn't last. While a module loads there's no `Application` yet, so nothing may read a static field of an app's own class there
  unless it's known to be harmless: a class that fails to start up stays broken until the process ends.
- `hook/HomeDots.java` draws the page dots over the home screen, in the overlay of `WorkspaceContainer`, so there's no view of ours in it. It asks One UI's
  `FastRecyclerView` how far it's scrolled, whether a finger is on it and which page is next. They go with the search bar's transparency and never show together with One UI's own. The
  log says "page dots: ..." the first time.
- `hook/DockHooks.java` swaps the dock and that bar. It's all or nothing: if one of the numbers can't be hooked, all of One UI's stay. One UI's
  dock keeps every touch in its area, so touches on the bar's part of it are passed on. Some of the room above the bar goes to the top of the dock, for the page dots. The log says "search bar at ..., dock at ...".
- `hook/EditHooks.java` dresses One UI Home's edit mode. The buttons' common class has a scrambled name, so it's found as the parent of one
  that doesn't. `draw/EditBar.java` is the background of One UI's own panel and wraps the row of buttons wherever it ends up. The log says
  "edit mode on screen" with the card's size.
- `hook/Link.java` is the line between the app and the hooked ones. The app asks with a broadcast that only an app signed with the module's key
  can send (`core/Status.java`), and each process answers with its version, a number for the settings it started with (`ui/Parts.java`,
  `stamp`), and how many steps failed. It also listens for the module's own updates. The question brings the settings along (`core/Carry.java`), so
  those that don't need a restart work at once.
- `hook/Kept.java` keeps them in `materialone_settings` in the app's device-protected storage, and picks the newer of that and LSPosed's copy when
  the app starts. Restarting from the app writes the same file with root first (`ui/Running.java`, `command`), since One UI Home is back within a tenth
  of a second. The log says "settings: handed over by the app" or "settings: from LSPosed".
- `glance/GlanceView.java` draws a card at a Pixel's size and only gets smaller, down to 70%, when the row is too low for it.
  `GlanceHooks.Row.start` works out the margin that puts the words at the right distance from the side of the screen, not of the page. The view
  tells its parents not to take the touch from the moment a finger lands, and lets go once it moves up, down or where there's no card, or
  rests on an empty spot for long enough that One UI's edit mode is about to open.
- `glance/Music.java` reads the song from the session that comes with every player's notification. One UI Home's own notification listener hears
  about those, so there's no permission to give.
- `draw/PopMenu.java` is the long-press menu, a plain popup window with Pixel Launcher's sizes. At a Glance waits for the long press by itself,
  since some of its cards are other apps' views, and `WorkspacePot.isTapVacantCellEvent` says no while a finger is on its words, or One UI's
  edit mode would open on top. Suggested apps ask `LauncherApps` for shortcuts, which only the default home app may do, and One UI Home is
  that. Hidden suggestions are kept in One UI Home's own storage. The screen with the cards can only be opened by apps that may hold widgets.
- `core/Palette.java` also mixes Google's see-through layers (`mix`). Android 17 makes them from the palette by lightness (`withLStar`) and strength.
- `hook/CardHooks.java` does what's inside a notification: icon, text sizes and the arrow, once One UI has filled it. Custom layouts stay as they are. It also turns One UI's row below
  the notifications into three buttons. "Clear all" and settings are One UI's own, moved and repainted; only history is new.
- `core/Palette.java` keeps the palette for each of Android's internal resource objects, which are replaced when the palette changes. Once a
  second at most it compares two colors with the real ones, in case that ever stops being true.
- `hook/ResourceHooks.java` swaps artwork by hooking `ResourcesImpl.loadDrawable` and returning the drawables in `draw/`.
- `hook/SliderHooks.java` repaints stock horizontal sliders in `onDraw`.
- `hook/DialogHooks.java` centers alert dialogs and moves the buttons to the end.
- `hook/FontHooks.java` answers font lookups by name.
- `hook/PaletteOverlay.java` drops Samsung's per-app palette overlay in Settings so Material roles can win.
- `hook/SafetyStop.java` turns the module off inside an app after 3 crashes in 5 minutes. In SystemUI and One UI Home
  it also counts 4 starts in a row that didn't last 20 seconds.
- `hook/ClockHooks.java` finds One UI's lock screen. It comes from the Always On Display app, which SystemUI loads as a plugin, so its classes are only
  there once `PluginFaceWidgetManager.onPluginConnected` has run.
- `hook/LockPage.java` is the lock screen's clock, date and At a Glance. It's a layer in `keyguard_status_view`, right above One UI's clock container, which it hides but still
  follows: before each frame it takes over its alpha, scale and distance from where it rests. So it fades, unlocks and moves against burn-in with One UI's.
  Where everything goes is in `draw/LockPlan.java`. One UI computes where notifications and widgets start from the top of its clock and that clock's
  height (`SecKeyguardClockPositionAlgorithm`), so `getTopMargin` gets whatever makes that come out at the right place. The animation in between is a
  spring that has One UI look again on every frame (`positionClockAndNotifications`).
  With cards, One UI has its row of icons on Always On Display in `common_notification_widget`. With icons or a dot the same view holds another
  layout, one that goes over the status bar, and there are no cards.
  One UI takes every finger that isn't on something of its own (`isInContentBounds`) as the start of unlocking. The date and the cards say they are
  something. When a finger on them turns out to swipe up, its events go to `KeyguardTouchAnimator` from the first one on.
  On the inner screen with cards, the notification list is moved to the right half with its `translationX`, and only while the lock screen is there.
  `hook/InnerShade.java` starts from wherever the list is when the shade opens. `getMinStackScrollerPadding` gets the cards' start there, since it can be higher than the clock.
- `hook/LockClock.java` is the inner screen with One UI's widgets on it: a view inside One UI's clock view. One UI's digits still get the time, but take no room and aren't seen. That
  view is as large as the small clock, so what's below keeps its order, and the large one is drawn far outside of it. The date and the icons get an
  animation matrix. Before each frame it looks for notifications, widgets and the player where the large one would be.
- `draw/Face.java` is one look for the clock, small, large and on the way. `Digits` is the base of those with digits, and each digit moves by itself.
  `Outlines` mixes a digit's weights point by point; the outlines are in `assets/clock*.bin`, made by `tools/clock.py` from Google Sans Flex, Fraunces, Big
  Shoulders and Grandstander, all under the SIL Open Font License (`assets/fonts`). `draw/Ink.java` has the colors,
  and `core/Tone.java` the math for the two sliders. `core/ClockLook.java` is everything that's set about the clock, as the app and SystemUI both read it.
- `hook/PickerHooks.java` is Wallpaper and style (`com.samsung.android.app.dressroom`), and only adds a row to its first page, in the place of one that
  this phone doesn't have.
- `hook/PromptHooks.java` is the fingerprint and PIN prompt (`com.samsung.android.biometrics.app.setting`), `hook/ShotHooks.java` the bar after a
  screenshot (`com.samsung.android.app.smartcapture`). Nobody can tell these two about new settings while they aren't running, so they ask Material
  One's provider for them each time they start (`hook/Link.java`), and start over if that changed something: 20 seconds later at the earliest, never
  with a window open, and never while Samsung capture has a service going, such as a screen recording.

Because everything goes by resource name, other Samsung apps may work if you add them to the module's scope in LSPosed.

- `hook/MotionHooks.java` is One UI Home's part of the animations. One UI keeps its numbers for opening and closing apps behind two interfaces
  that are handed to everything that needs them, and its cheaper phones get other numbers. A `Proxy` stands in front of both: it answers for a
  dozen numbers and passes on the rest. The getters are too short to hook (they get copied into their callers), so the two `Lazy` fields they read
  are replaced when the object is made. The exact window curve has six numbers more than One UI's four, so it's set on the calculator itself.
- `hook/HomeDepth.java` is the blur and size of the home screen behind an app. One UI has a blur of its own there, icon by icon and only with
  swipe gestures. Its progress is used to know which way things go; the effect is one `RenderEffect` on the view that holds all of home (the
  flying icon isn't in it) plus Samsung's blur for the wallpaper. Size is an animation matrix, so One UI's own values stay as they are. If One UI
  never says that it's over, everything is cleared after 2.5 seconds. Once an app is in front it stays blurred, out of sight, until the way back
  begins: the screen's own stop and start tell when. If home comes back without an animation, or was never covered, it comes into focus by itself.
- `hook/HomeReveal.java` is the entrance after unlocking. SystemUI calls One UI Home for that; the class that answers has no readable name, so it's
  found by the interface it implements. One UI's own fade and springs still run and report that they're done, but the springs start at full size. Ours
  is an animation matrix and a `RenderEffect` on the view with all of home, and a fade on its parts one by one, which costs less than fading the whole screen.
- Scrolling the quick panel: the tiles are masked with a small gradient (`FadeMaskKt.fadingEdge`), and only the point where it stops being clear is
  moved, from 3/4 of the clock row's height to its end. It's recognized by One UI's own sums; a mask with other numbers is left alone.
- `hook/SleepHooks.java` turns the screen off. Android's `ColorFade` takes a picture of the screen, lays it over everything and darkens it with a small
  program for the graphics chip, on One UI's clock of 320 ms. Only the text of that program is replaced (`ColorFade.loadShader`), and only for One
  UI's own kind of fade; the picture, the 320 ms and the moment the screen really goes off stay One UI's. The shape is that of SystemUI's
  `LiftReveal`, and the first formula in it turns One UI's curve into a Pixel's, frame by frame within 1%. If the program doesn't compile, or One UI's own looks different after an update, One UI's runs. `hook/SleepGuard.java` keeps a note in
  `/data/system/materialone_screen_off` during the first tries: if Android went down twice while one was open, there's no third.
- `hook/ShadeMotion.java` moves the shade. One UI's animator for it is told how far the panel is open and fades five groups of views. The edge between the
  last of them and the notifications goes from the top of the screen to its place, in step with that number: tiles and sliders are cut off there with clip bounds,
  the list of notifications hangs on it with an animation matrix, and the clock and the battery get a transparency of their own. So touches and layout don't know about
  it. The curves are Android's `ShadeInterpolation`: blur and tint from it go in where One UI asks for its own (`SecPanelWindowBlurBinder.getInterpolation`). The list stays put on the lock
  screen and while a pop-up is on screen, because it's visible there before anything opens; from the lock screen the tiles just come down. The light on waking is
  Android's own `PowerButtonReveal` after the power button, on a Pixel's curve, and `LiftReveal` otherwise, both of which One UI still has, in place of Samsung's circle.
- `hook/SideSwipe.java` is the way sideways between separate panels. One UI's `PanelTransitionAnimator.slide` gets how far along it is, and sets
  transparency and place of three views on the notifications' side; those get other numbers right after. Quick settings move and fade inside Compose, by
  one fraction. That's held at 0 on the way, and the view around them moves instead.

## Building

Needs JDK 17+ and an Android SDK with `platforms;android-37.0` and `build-tools;37.0.0`.

    ANDROID_HOME=/path/to/sdk ./build.sh

The key that signs the released app isn't included. `build.sh` makes a key of your own (`keystore.jks`) the first time. Android only installs
updates signed with the same key, so uninstall the released app before you install a build of yours, and don't share that file.


Google Sans Flex is included under the SIL Open Font License (see `assets/fonts`). Material Symbols and
Material Icons are Google's, under the Apache License 2.0.

## Made by

**Quinn O'Brien-Curcie**

- Instagram: [@quinnobriencurcie](https://instagram.com/quinnobriencurcie)
- Telegram: [@QuinnOBC](https://t.me/QuinnOBC)

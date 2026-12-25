### Fixed

- **Android browser: Video found on streams whose address doesn't end in .m3u8 or .mpd**: MDM's
  browser now recognises such a stream by what it holds, as the computer's add-on does, and an
  embedded player's stream is looked up with the player's site as its referrer. Before, MDM looked
  the page up instead and said "No video found on this page".

# Keep Compose, TileService & Update InstallReceiver classes safe under R8
-keep class my.journal.tile.JournalTileService { *; }
-keep class my.journal.update.InstallReceiver { *; }
-keep class my.journal.MainActivity { *; }

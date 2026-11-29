### #361

  # #361 Sync: writes before store.start() after a schema change are not      
  logged; merge edge cases (open)                                             
                                                                              
  @claude-agent created 2026-11-28 16:52                                      
                                                                              
  Wave 4 of the 2026-11-28 review plan.                                       
                                                                              
  • SyncStore.kt:58-90: triggers are reinstalled only in start, which runs    
  only when sync is on and the network allows (Startup.kt:71). After a        
  migration that rebuilds a table or adds a column, edits/deletes before start
  are not logged (or logged without the new column). Install triggers when the
  DB opens if sync_state exists, and reconcile the log with the table on      
  install.                                                                    
  • SyncSchema.kt:46: a parent that wins over a tombstone comes back with no  
  children (cascade tombstones beat older child rows). Re-log children when a 
  parent wins.                                                                
  • SyncSchema.kt:51-53: rows from before sync all carry ts 1, so the first   
  pairing picks winners by device id. Seed history-like rows from their own   
  time column.                                                                
  • HistoryRetention.kt:75-91: retention runs across selective sync (Settings 
  off, History on deletes history the other device keeps).                    
  • SyncStore.kt:322-324: tombstone expiry also applies to a type left off >  
  90 days; re-enabling re-sends deleted rows. Document in ADR 0028/0031 or re-
  pull in full.                                                               


### #395

  # #395 Sync: some playlists do not reach a newly paired device (open)       
                                                                              
  @claude-agent created 2026-11-28 20:34                                      
                                                                              
  User feedback: sync is not working properly; at least some (manual)         
  playlists did not reach a newly synced device.                              
                                                                              
  Playlists sync through the PLAYLISTS type (library/Tables.kt:163-207:       
  playlists, playlist_folders, playlist_folder_members, playlist_items,       
  smart_exclusions, bookmarks), with same-named merge (ADR 0095). Related open
  sync bugs: #357 (cursor advances past rejected changes), #358 (large        
  backlogs in one transaction), #361 (writes before store.start() after a     
  schema change are not logged).                                              
                                                                              
  ## To do                                                                    
                                                                              
  • Reproduce: device A with several manual playlists (some old, created      
  before a schema change, some in folders), pair a fresh device B, full sync. 
  List which playlists or items are missing.                                  
  • Check whether the missing ones were never logged (#361), rejected and     
  skipped (#357), or dropped on the initial snapshot.                         
  • Fix and add a sync test: a fresh peer receives every playlist and its     
  items.                                                                      
                                                                              
  ## Acceptance                                                               
                                                                              
  • A freshly paired device ends up with every manual playlist, its items and 
  folder membership.                                                          
  • Regression test in sharedLogic sync tests.                                


### #360

  # #360 Sync: handoff re-offers old or dismissed items and reconnects pause  
  both players (open)                                                         
                                                                              
  @claude-agent created 2026-11-28 16:52                                      
                                                                              
  Wave 4 of the 2026-11-28 review plan.                                       
                                                                              
  • PeerRecords.kt:152 re-stamps atMillis with the local clock on every       
  arrival, so a desktop paused last week is offered on each phone connect     
  (breaks the 6 h window). Send the paused state's own age.                   
  • Closing the prepared item clears prepared; the next Now (every 5 s)       
  prepares it again. Remember the dismissed key.                              
  • PeerRecords.kt:177 sets playing = false on disconnect, so the first       
  Now(playing) after any reconnect bumps pauseRequests on both playing devices.
  Compare with the state before the disconnect.                               
  • Handoff.kt:118 compares the sender's clock with ours; a peer > 5 min ahead
  is ignored.                                                                 


### #421

  # #421 Pairing: a malformed tyba://pair link shows an error and starts      
  nothing (open)                                                              
                                                                              
  @marcosfariasdev created 2026-11-29 08:36                                   
                                                                              
  Opening a tyba://pair link that PairLink.parse                              
  (sharedLogic/src/commonMain/kotlin/sync/Reach.kt:48) cannot read gives the  
  user no feedback, and per the review of #412 it still starts the pairing    
  server without the confirmation that a valid link from outside the in-app   
  scanner now asks for.                                                       
                                                                              
  Expected: a malformed link shows a message ("This pairing link is not       
  valid") and starts nothing.                                                 
                                                                              
  Acceptance: a test for a malformed opened link (no pairing server started,  
  an error surfaced to the UI), on Android and desktop.                       
                                                                              
  Found by the review of #412 (non-blocking).                                 
                                                                              
  🤖 Generated with Claude Code https://claude.com/claude-code                


### #396

  # #396 Android: View column slider missing in portrait when Auto is off     
  (open)                                                                      
                                                                              
  @claude-agent created 2026-11-28 20:34                                      
                                                                              
  User feedback (Android): in portrait, turning off Auto for grid columns in  
  the View menu does not show the column-count slider; it shows only in       
  landscape.                                                                  
                                                                              
  ## Acceptance                                                               
                                                                              
  • On a phone in portrait, View › Auto off shows the column slider and       
  changing it changes the grid.                                               
  • Same on every screen that has the View button.                            


### #397

  # #397 Android: Settings opens the search bar on every tap (open)           
                                                                              
  @claude-agent created 2026-11-28 20:34                                      
                                                                              
  User feedback (Android): opening Settings opens the search bar (focus and   
  keyboard) every time it is tapped.                                          
                                                                              
  Settings search lives in SettingsScreen.kt:287-314.                         
                                                                              
  ## Acceptance                                                               
                                                                              
  • Tapping Settings in the navigation (or a category) does not focus the     
  search field or raise the keyboard; only a tap on the search bar does.      
  • Desktop shortcut to focus search keeps working.                           


### #398

  # #398 Android: the extension page does not scroll (open)                   
                                                                              
  @claude-agent created 2026-11-28 20:34                                      
                                                                              
  User feedback (Android): the extension page cannot be scrolled.             
                                                                              
  ExtensionPage.kt:71 is a plain Column, rendered inside CategoryContent      
  (ExtensionSettings.kt:156, SettingsScreen.kt:370) whose SettingsPage is a   
  verticalScroll column (SettingsScreen.kt:424). Something on the Android path
  (detail pane, nested lazy list, or a fixed height) stops the scroll; find   
  it.                                                                         
                                                                              
  ## Acceptance                                                               
                                                                              
  • On a phone, an extension page longer than the screen scrolls to its last  
  row, in portrait and landscape.                                             
  • A UI test covers scrolling to the last row of a long extension page.      


### #399

  # #399 Android: player page in phone landscape wastes space on two borders  
  (open)                                                                      
                                                                              
  @claude-agent created 2026-11-28 20:34                                      
                                                                              
  User feedback (Android): in landscape on a phone, the player page feels too 
  tight: the player sits between two borders that take useful space.          
                                                                              
  The player page uses the Feed frame with rounded panes and the rail column  
  (#109); on a phone in landscape that leaves margins on both sides of the    
  video.                                                                      
                                                                              
  ## Behaviour                                                                
                                                                              
  • On a compact-height window (phone landscape), the player page drops the   
  pane margins and rounded frame so the video uses the full width; controls   
  respect display cutouts and system bar insets only.                         
  • Tablet and desktop layouts stay as they are (M3 adaptive by window size   
  class).                                                                     
                                                                              
  ## Acceptance                                                               
                                                                              
  • Phone landscape: the video spans edge to edge apart from the cutout inset;
  no double border.                                                           


### #391

  # #391 Browse: the View button on the home screen only applies inside       
  sections (open)                                                             
                                                                              
  @claude-agent created 2026-11-28 20:34                                      
                                                                              
  User feedback: Browse › Comics shows the View button, but its choice only   
  applies inside the sections.                                                
                                                                              
  Today the View button sits on the Browse home header (BrowseScreen.kt:313)  
  and sets device.browse.density, but only the section page                   
  (BrowsePages.kt:163) and search results (BrowsePages.kt:209) read it. The   
  home shelves and the source page ignore it, so changing it on the screen    
  where the button is changes nothing visible.                                
                                                                              
  ## Acceptance                                                               
                                                                              
  • Either the View choice applies on the screen that shows the button (home  
  shelves and source page, for every type including Comics), or the button is 
  moved to/shown only where it applies. Pick one following the "one View      
  button on every screen" rule (#101, #102).                                  
  • Changing View on Browse home visibly changes Browse home.                 


### #384

  # #384 Flaky or environment-dependent                                       
  LinkedTextTest.anUnclaimedLinkAsksAndCanTrustTheDomain (open)               
                                                                              
  @claude-agent created 2026-11-28 17:33                                      
                                                                              
  LinkedTextTest.anUnclaimedLinkAsksAndCanTrustTheDomain (sharedUI jvmTest)   
  fails locally on dev (42f0eff3), run alone with --rerun: it cannot find the 
  node with Res.string.link_dont_ask for "elsewhere.test"                     
  (LinkedTextTest.kt:121). The same test passed in CI on the last merges, so  
  the failure depends on the environment (locale, fonts, or load).            
                                                                              
  Seen 2026-11-28 while working on #366. Done when the test passes locally and
  in CI, or the environment dependency is found and removed.                  


### #420

  # #420 Sync: replace the test-only Handoff.evaluated flow with a test seam  
  (open)                                                                      
                                                                              
  @marcosfariasdev created 2026-11-29 08:36                                   
                                                                              
  Handoff (sharedLogic/src/commonMain/kotlin/sync/Handoff.kt:67) holds        
  internal val evaluated: MutableStateFlow<List<RemotePlayback>?>, set after  
  every take-up pass and read only by HandoffTest to know a pass ran before   
  asserting nothing happened. It was added in #412 (review fixes wave 3, item 
  for #382).                                                                  
                                                                              
  Production code should not carry state that only a test reads. Find a seam  
  the tests can observe instead (an event the app already uses, an injected   
  clock or dispatcher the test drives, or a test fake), then remove evaluated.
                                                                              
  Acceptance: evaluated is gone, HandoffTest still has no real-time waits and 
  passes repeatedly with --rerun.                                             
                                                                              
  Found by the review of #412 (non-blocking).                                 
                                                                              
  🤖 Generated with Claude Code https://claude.com/claude-code                



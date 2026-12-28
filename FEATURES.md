# Huzaifchat — Features Checklist

Status legend: **Done** | **Partial** | **Not done** | **Pending** (not yet started)

## Section 1 - Settings home and Account
- [x] Profile photo — **Done** (custom photo picker saved as compressed Base64 in `users/{uid}.photoBase64`, fallback to Google photo or initials; owner-only write in rules)
- [x] Profile name — **Done** (editable in Edit profile sheet, synced to Firestore)
- [x] Username (read-only) — **Done** (permanent `huz_XXXXXXX`, read-only in UI & rules, Copy & Share buttons)
- [x] Short note (status/bio) — **Done** (editable up to 60 chars with quick presets, saved in `users/{uid}.shortNote`, tappable pill on profile card)
- [x] Search in Settings — **Done** (real-time search filtering all visible Settings sections & rows)
- [x] Profile QR code — **Done** (scannable QR encoding `huzaifchat://user/{username}` with Copy & Share)
- [x] Edit profile — **Done** (sheet editing photo, name, short note, and About; username locked)
- [x] Add account — **Done** (up to 3 isolated Google accounts via Credential Manager + separate `FirebaseApp`)
- [x] Log out — **Done** (per-account logout clearing only that account's local cache/prefs)
- [~] Delete account — **Partial** (deletes Firestore profile/security/privacy docs and attempts Firebase Auth deletion while keeping username permanently reserved; if Firebase requires recent login, asks user to sign in again to finish removing the Auth record; existing sent messages inside other chats remain)
- [x] Two-step PIN — **Done** (6-digit PIN stored strictly as salted SHA-256 hash in owner-only `users/{uid}/security/account`; enforced on account launch/switch; plaintext PIN rejected by rules)
- [ ] App passkey — **Not done** (no button added; real WebAuthn/FIDO2 passkeys via Credential Manager require an HTTPS Relying Party server with `/.well-known/assetlinks.json` and challenge verification, which is not yet provisioned)
- [x] Security notifications — **Done** (owner-only toggle and private activity log in `users/{uid}/security_events` recording PIN and profile security events; clearable)

## Section 2 - Privacy
- [x] Last seen: Everyone / My contacts / Contacts except / Nobody — **Done** (enforced in `firestore.rules` via owner-only `users/{uid}/privacy/settings` + server-gated `users/{uid}/profile_fields/last_seen`; masks public `users/{uid}` when restricted)
- [x] Online: Everyone / Same as last seen — **Done** (enforced in `firestore.rules` on `profile_fields/online` and masks `users/{uid}.online` when restricted)
- [x] Profile photo: who can see — **Done** (enforced in `firestore.rules` on `profile_fields/photo`; scrubs public `photoUrl`/`photoBase64` when restricted)
- [x] About: who can see — **Done** (enforced in `firestore.rules` on `profile_fields/about`; scrubs public `about`/`shortNote` when restricted)
- [x] Links: who can see — **Done** (enforced in `firestore.rules` on `profile_fields/links` with Everyone / My contacts / Contacts except / Nobody)
- [x] Status: who can see — **Done** (opens existing `StatusPrivacySheet`; enforced in `firestore.rules` via `allowedViewerIds` & `users/{uid}/privacy/status`)
- [x] Read receipts — **Done** (enforced in `firestore.rules`: direct chat messages cannot transition to `'read'` if either participant disables read receipts; groups always allow `'read'`)
- [x] Default disappearing timer — **Done** (saved per account in `users/{uid}/privacy/settings` and configurable for new threads)
- [x] Who can add me to groups — **Done** (enforced in `firestore.rules` on `chats/{chatId}` member-add rule #8; closed admin bypass in rule #9)
- [x] Blocked accounts — **Done** (opens existing `BlockedUsersSheet` directly from Privacy settings; enforced in `firestore.rules`)
- [x] App lock — **Done** (6-digit salted SHA-256 PIN in owner-only `users/{uid}/privacy/locks`; plaintext PIN rejected by rules; gates app launch)
- [x] Chat lock — **Done** (locked chat IDs stored in owner-only `users/{uid}/privacy/locks`; hidden inside a collapsible "Locked chats" section requiring PIN)
- [x] Disable link previews — **Done** (stored in `users/{uid}/privacy/settings`; disables inline link preview cards inside `ChatThreadScreen`)
- [x] Privacy checkup — **Done** (interactive 3-step guided wizard inside Privacy settings reviewing presence/profile, groups/receipts/links, and app lock)

## Section 3 - Chats and Appearance
- [x] Enter is send — **Done** (per-account DataStore preference wired to keyboard Send action in `ChatThreadScreen`)
- [~] Media visibility — **Partial** (per-account toggle saved and shown in Chats settings; gallery auto-save is deferred until media file attachments are wired into the composer)
- [x] Font size — **Done** (Small / Medium / Large per-account setting applied live to message bubbles in `ChatThreadScreen`)
- [x] Default reactions — **Done** (customizable up to 6 quick reaction emojis persisted per account and applied in `ChatThreadScreen`)
- [x] Archived chats — **Done** (long-press any chat row to Archive/Unarchive; collapsible "Archived" banner in `ChatsScreen`; stored per user in `users/{uid}/chat_prefs/{chatId}`)
- [x] "Keep chats archived" — **Done** (per-account toggle controlling whether new unread messages stay inside Archived or pop back to main inbox)
- [~] Backup — **Partial** (saves private snapshot of chat lists, archive states, chat metadata summaries, and privacy flags to owner-only `users/{uid}/backups/latest`; does not back up full encrypted message histories across shared chats)
- [~] Restore — **Partial** (restores private chat lists and archived states from `users/{uid}/backups/latest`)
- [~] Transfer — **Partial** (exports a portable JSON bundle via Android Share Sheet rather than direct Wi-Fi Direct device-to-device transfer)
- [x] Chat history (export, clear, delete) — **Done** (export JSON summary, Clear all chats for me, and Delete all chats for me via `users/{uid}/chat_prefs/{chatId}`; never deletes other members' copies)
- [x] Chat theme — **Done** (default chat theme picker in Appearance settings used as fallback for chats without a custom theme)
- [x] App theme — **Done** (System / Light / Dark mode plus 6 free original accent palettes persisted per account)
- [~] App icon (free, original designs) — **Partial** (4 free original in-app Huzaifchat icon designs selectable in Appearance and reflected inside the app; avoids dynamic `<activity-alias>` switching to keep `MainActivity` launching reliably on all devices/emulators)

## Section 4 - Lists and tools
- [x] Lists: Unread — **Done** (built-in filter chip on Chats screen showing conversations with unread messages)
- [x] Lists: Favorites — **Done** (built-in filter chip + editable private `preset_favorites` list in `users/{uid}/chat_lists`)
- [x] Lists: Groups — **Done** (built-in filter chip on Chats screen showing group chats)
- [x] Lists: custom lists, shown as chat filters — **Done** (create, rename, delete, assign chats in Lists manager; strictly owner-only in `firestore.rules`)
- [x] Broadcast lists — **Done** (create/edit/delete private lists in owner-only `users/{uid}/broadcast_lists` and send individual 1-to-1 messages so recipients stay hidden from each other)
- [x] Events with RSVP — **Done** (create/delete events in `events/{eventId}` with member-only access; invited members update only their own `rsvps[uid]` key between Going / Maybe / Can't go, enforced in `firestore.rules`)

## Section 5 - Notifications, Storage, Accessibility
- [ ] Message tones — Pending
- [ ] Group tones — Pending
- [ ] Vibration — Pending
- [ ] Mute — Pending
- [ ] Free up storage — Pending
- [ ] Network usage — Pending
- [ ] Upload quality — Pending
- [ ] Auto-download on mobile data — Pending
- [ ] Auto-download on Wi-Fi — Pending
- [ ] Auto-download on roaming — Pending
- [ ] High contrast — Pending
- [ ] Animation control — Pending
- [ ] App language: English — Pending
- [ ] App language: Pashto (right-to-left) — Pending

## Section 6 - Help and family
- [ ] Help center — Pending
- [ ] Contact us — Pending
- [ ] Feedback — Pending
- [ ] Privacy policy — Pending
- [ ] Invite by share link — Pending
- [ ] App updates — Pending
- [ ] Parental controls (link by QR with child's consent, visible to child, privacy settings only, no message reading) — Pending

## Section 7 - Advanced (ask before building)
- [ ] Stickers and suggestions — Pending
- [ ] Recent media suggestions — Pending
- [ ] Voice transcripts — Pending
- [ ] Linked devices — Pending
- [ ] Live location — Pending
- [ ] Proxy — Pending
- [ ] AI agents — Pending
- [ ] Camera effects — Pending
- [ ] Voice and video calls — Pending
- [ ] Call privacy — Pending
- [ ] Less data for calls — Pending

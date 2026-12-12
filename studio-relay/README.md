# Studio chat relay

LAbel uses this Cloudflare Worker for Studio playback synchronization and chat. The room code is the invitation. Each chat window lasts 24 hours from room creation, and the server keeps up to 80 recent messages per room. Expired chat is excluded from reads and cleaned up by a Durable Object alarm. Ending a Studio deletes its chat immediately.

## Deploy

From the repository root, run these commands with Node.js and a Cloudflare account.

```sh
npx wrangler login
npx wrangler deploy --config ./studio-relay/wrangler.toml
```

Wrangler prints the HTTPS address. In Android Studio, build and install the updated LAbel app. Go to **Studio → Server settings**, enter the printed address, and tap **Save and test**. Existing Studio sessions stay on their original relay. Start a new session on this address to use chat.

To restrict access to people you invite, set a server key and enter the same value under **Server key** in LAbel. Share Studio invites with the intended listeners, since LAbel includes the server key in the invite.

```sh
npx wrangler secret put STUDIO_KEY --config ./studio-relay/wrangler.toml
```

## Private Space for Two

If the chat relay is already deployed, run the deploy command above to install the Private Space migration. Keep the same Worker name, URL, and server key. If you customized the Worker name, check the `name` in `studio-relay/wrangler.toml` before deploying.

If Wrangler asks for static files, run the explicit `--config` command from the LAbel repo root. The relay entry point is `studio-relay/relay.mjs`. In the app, use **Space → Relay settings → Save and test** to confirm that the exact Worker configured on your phone reports Private Space support.

1. Install the updated app on both phones. Set both apps to the same Studio relay.
2. Open the **Space** tab beside **Studio**. Create an account on each phone and save each recovery key privately. This version uses a recovery key for sign-in on the same relay. There is no email reset if a key is lost.
3. Create and name the space on one phone. Tap **Create partner invite**, copy the code, and send that code to your partner.
4. On the second phone, paste it into **Partner invite code** and tap **Join your partner**. On the first phone, tap **Refresh space**.
5. Tap **Listen together** on both phones. The first person to open the session becomes its host. Ending the session leaves the space available for the next visit.

An account can belong to one space. An invite works once for a second account and expires after 24 hours. Generating a new invite cancels the previous one. Private Studio access is checked against the two memberships even if someone learns its Studio code.

## Photo wall and voice recordings

Deploy the updated relay with the command above, then install the updated Android app on both phones. Existing space memberships work with the new media endpoints. The relay's `/health` response reports `"spaceMedia":true` after the media update is live.

- In **Space → Photo wall**, add up to seven photos total. Either member can rearrange the wall, choose its cover, or remove a photo. Photos are resized and saved as JPEG.
- In **Space → Voice recordings**, tap **Record voice** to record a standalone voice note or take.
- To sing along, start a song, open **Now Playing → Lyrics**, and tap **Record voice**. Headphones help keep music out of the microphone. Use **Stop recording**, **Preview**, and **Save to Space**. This records microphone input.
- Either member can play, download, or remove a shared take. A space holds up to five recordings. The app records up to 90 seconds per take and saves an M4A file. Uploaded files are capped at 1 MiB each.
- After changing media on one phone, tap **Refresh shared media** on the other. Photos and recordings stay in the space when a listening session ends.

## Our Mixtape

Deploy the updated Worker to the relay both phones already use, then install the updated app on each phone. The relay reports `"spaceMixtape":true` at `/health`. Existing paired accounts can open the mixtape immediately.

- Play a track, open **Space → Our Mixtape → Open mixtape**, then tap **Save current song**. Add an optional note of up to 160 characters.
- Either partner can save or remove a song. The mixtape holds up to 50 distinct YouTube tracks and displays the newest additions first. If both people save the same track, the first note stays with it.
- Reopen the mixtape or tap **Refresh** to see changes from the other phone. Tap a track to play from there or tap **Play mixtape** to start with the newest track. During a Studio session, the host starts playback.
- Tracks and notes stay in Private Space after a listening session ends. A removed track and its note disappear from the shared list for both people.

## Check with two phones

Start a Studio on the first phone and join on the second. Start a song, send a text with emoji and a sticker in both directions, and check that playback continues. Disconnect and reconnect the second phone to check that chat history comes back. End the Studio to verify that its invitation stops working.

Run the relay unit tests from the repository root with Node.js 24 or later.

```sh
node --test studio-relay/*.test.mjs
```


## Private Space alerts

For real Android push notifications, configure the Firebase Android app and the Worker service-account secret in the [publishing guide](../docs/publishing.md#enable-private-space-push). When a private room is opened, the relay alerts the other member. When a private Studio chat message arrives, it alerts the partner unless the partner is viewing that chat. Notifications use generic text and never include the message body. Anyone using a build without Firebase can continue using the existing in-app banners.


## Saved Studio Sessions

Both partners can save an active private Studio and replay it after the room ends. The relay records the last 60 track starts in listening order from the host’s playback updates. Saving the same room updates its saved session. Each space can keep up to 20 saved sessions.

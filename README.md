# Turtle Tube

Keep YouTube favourites, videos, playlists and channels on your own device, with trackers stripped from every link. No account, no algorithm, no analytics.

## Build (Android)

Copy `icon.png` and `small-icon.png` into `www/`, then:

    npm install
    npm run android:add    # first time only
    npm run android:open

After any change: `npm run android:sync`

## Network use

None, unless you switch on video names or thumbnails (contacts YouTube) or set up WebDAV (contacts your server).

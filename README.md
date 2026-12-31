# Competitor Pulse

Watches what competitors publish on Facebook, Instagram and their websites, and shows it in one feed.

- **Feed** – new posts, newest first. Ticking *Read* is shared: everybody sees who read it and when.
  *Check now* (also in Settings) looks for new posts right away.
- **Settings** – competitors and their links, the result of each link's last check, Apify usage.
- **Accounts** – everybody is an admin.

## Run

Needs Java 25. Get a token at <https://console.apify.com/settings/integrations>.

    APIFY_TOKEN=… PULSE_ADMIN_EMAIL=you@example.com PULSE_ADMIN_PASSWORD=… ./gradlew bootRun

Open <http://localhost:8090>. The admin settings count only while there are no accounts; without a password, one is
generated and written to the log. `./gradlew test` runs the tests; they never call Apify.

| Variable | Default | |
|---|---|---|
| `APIFY_TOKEN` | – | nothing is checked without it |
| `PULSE_CRON` | `0 0 6-20/2 * * *` | 8 checks a day, every 2 hours from 6:00 to 20:00 |
| `PULSE_ZONE` | `Europe/Prague` | time zone of the schedule and of the times shown |
| `PULSE_MAX_CHARGE_PER_RUN` | `1.00` | the most one Facebook or Instagram run may cost, in USD |
| `PULSE_STORAGE_DIR` | `~/.competitor-pulse` | all data and post images; back this up while the app is stopped |
| `PULSE_PORT` | `8090` | |

## How checking works

- All links of a platform share one Apify run, which asks only for posts since the last successful check. Apify charges
  per post returned, so frequent checks without new posts cost little.
- A new Facebook or Instagram link starts with up to 10 posts of the last 14 days.
- A website page is watched for new links. The first check only learns the links that are there. Pages that need
  JavaScript to show their content are reported as an error in Settings.

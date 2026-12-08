# Wilco's Thunderbird

A personal build of [Thunderbird for Android](https://github.com/thunderbird/thunderbird-android): the latest upstream
`main` branch plus the commits in this repository. It installs as a separate app, **Wilco's Thunderbird**
(`net.thunderbird.android.custom`), next to the official Thunderbird app.

## Installing and updating

1. Open the [Releases](../../releases) page on your phone and download the newest APK.
2. Install it. Android asks once to allow installing apps from your browser.
3. Move your accounts: in the official app, use *Settings → Backup → Export settings*; in Wilco's Thunderbird, use
   *Settings → Backup → Import settings* with that file. Passwords aren't exported, so you're asked for them once.

**Automatic updates:** install [Obtainium](https://github.com/ImranR98/Obtainium) and add this repository's URL as an
app. Obtainium then notifies you about and installs new releases.

A new release is built every day that upstream changed, and whenever the custom commits change.

## What's different

### Send from any address

In the compose screen, tap the sender address and choose **Use another address…**. The field is pre-filled with the
current address with the part before the `@` selected, so to send from `shop@example.com` you only type `shop`. The
current identity's name and signature are kept. Your outgoing mail server has to accept the address.

### Reply from the address a message was sent to

Edit an identity (*Account settings → Sending mail → Manage identities*) and enable **Use for every address at this
domain**. Replies to a message sent to any address at that domain, e.g. a catch-all or alias address, are then sent
from that address. Those addresses are also treated as yours: they're left out of *Reply all* and shown as "me".
Only enable this if every address at the domain belongs to you.

When you reply to a message sent to another address at the domain of one of your identities, a hint under the sender
address says so. **Reply from it** sends this reply from that address; **Use every address** turns on the setting
above for the identity at that domain.

### Search

Search understands a subset of the Gmail search syntax. All words have to match, in any order.

|                                  Query                                  |                                           Finds messages                                           |
|-------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------|
| `invoice 2024`                                                          | containing both words (sender, recipients, subject, or text)                                       |
| `"order confirmation"`                                                  | containing the exact phrase                                                                        |
| `from:example.com`                                                      | from an address or name containing `example.com`                                                   |
| `to:shop@example.com`                                                   | sent to that address (To, Cc, or Bcc)                                                              |
| `cc:`, `bcc:`, `subject:`                                               | with the text in that field                                                                        |
| `in:sent`, `in:inbox`, `in:drafts`, `in:trash`, `in:spam`, `in:archive` | in that special folder                                                                             |
| `in:receipts`, `in:"Old Stuff"`                                         | in the folder with that name                                                                       |
| `in:anywhere`, `in:all`, `in:everywhere`                                | in all folders of the account (by default, a search started in a folder only searches that folder) |
| `is:unread`, `is:read`, `is:starred`, `is:unstarred`                    | with that status                                                                                   |
| `has:attachment`                                                        | with attachments                                                                                   |
| `after:2024/01/31`, `before:2024-02-01`                                 | dated on or after, or before, the date                                                             |
| `newer_than:7d`, `older_than:1y`                                        | newer or older than a number of days (`d`), weeks (`w`), months (`m`), or years (`y`)              |
| `from:alice OR from:bob`                                                | matching either term (`OR` in capitals)                                                            |
| `-from:newsletter`                                                      | not matching the term                                                                              |

While you type a search, suggestions under the search field complete operators and their values, like your folder
names after `in:`. In an empty search field, they list all operators.

Search first looks through the messages on your phone, which is instant. *Search messages on server* in the menu, or
pulling down the search results, sends the same query to your IMAP server, in each folder the search looks in, and adds
the messages it finds to the results.

When something in a search looks wrong, a notice above the results says what, and offers a corrected search: a folder
that doesn't exist (`in:recipts`), a misspelled operator (`form:bob`) or an invalid value (`is:unred`). A search in a
single folder offers to search all folders when it finds nothing, and search lists the folders it couldn't look in
because they don't sync, with a button to search them on the server.

#### Making search complete and fast

Search on the phone only finds messages the app has downloaded, and by default only the Inbox syncs. To sync another
folder, open it and choose *Folder settings → Enable sync* in the menu. To make search find everything in the synced
folders, change the account's *Fetching mail* settings:

- **Sync messages from:** *any time (no limit)*
- **Local folder size:** *all messages*
- **Fetch messages up to:** for example *32 KiB*. Text of messages up to this size is downloaded and indexed. Larger
  messages are downloaded partially, so attachments don't fill your phone.

This takes storage roughly in proportion to the number of messages (very roughly 100–200 MB per 10,000 messages with a
32 KiB limit) and the first sync takes a while.

For server searches, enable *Account settings → Search → Search message text on server* if your server has a full-text
index. On a self-hosted Dovecot server, enable the
[FTS Flatcurve plugin](https://doc.dovecot.org/main/core/plugins/fts_flatcurve.html); hosted providers such as Fastmail
already index mail. Without an index, searching message text on the server can be slow.

## Limitations

- **Daily quality:** this follows upstream's `main` branch, the same code as Thunderbird Daily.
- **OAuth sign-in** (Gmail, Outlook, Yahoo, AOL) is registered for the official app and likely doesn't work here.
  Accounts with a password or app password work.

## Maintenance

The custom changes are grouped into features, listed in [`.github/custom/features.txt`](.github/custom/features.txt)
with the features each one needs. Every commit names its feature in a `Custom-Feature:` trailer, and the commits of a
feature are kept together on `main`, in the order of that list. To propose a feature upstream, take its commits (and
those of the features it needs) and leave out the trailer.

[`.github/workflows/custom-build.yml`](.github/workflows/custom-build.yml) applies the features one by one onto the
latest upstream `main` in the build runner, runs the tests of the changed modules, builds the APK with the key in the
`CUSTOM_KEYSTORE_*` secrets, and publishes a release. Nothing is pushed back to this repository.

- A feature that no longer applies to upstream is left out, together with the features that need it.
- If the tests or the build fail with all features, the build is retried with only the basic features.
- The release notes list which features a build contains. When features are left out or the build fails, the workflow
  opens an issue named *Wilco's Thunderbird needs attention*, and closes it again after a complete build.

To fix it, rebase the commits onto upstream `main`, resolve the conflicts, and push to `main` (with
`--force-with-lease`); that starts a new build.

**Keep a backup of the signing key.** Without it, a new key is needed, and Android only accepts updates signed with
the same key, so the app would have to be uninstalled and set up again.

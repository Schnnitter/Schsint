package com.example.core.modules

/**
 * Curated, high-signal bundled fallback rulesets conforming to the official
 * WhatsMyName (CC BY-SA 4.0), Sherlock (MIT), and Maigret (MIT) schemas.
 * Users can update full upstream databases from GitHub inside the Modules tab.
 */
object BundledSignatures {

    val whatsMyNameJson: String = """
    {
      "license": ["CC BY-SA 4.0 - WebBreacher/WhatsMyName"],
      "authors": ["WebBreacher and contributors"],
      "categories": ["coding", "social", "tech", "creative", "community", "gaming"],
      "sites": [
        {"name": "GitHub", "uri_check": "https://api.github.com/users/{account}", "uri_pretty": "https://github.com/{account}", "e_code": 200, "e_string": "\"login\":", "m_code": 404, "m_string": "Not Found", "cat": "coding"},
        {"name": "GitLab", "uri_check": "https://gitlab.com/api/v4/users?username={account}", "uri_pretty": "https://gitlab.com/{account}", "e_code": 200, "e_string": "\"username\":", "m_code": 200, "m_string": "[]", "cat": "coding"},
        {"name": "Bitbucket", "uri_check": "https://api.bitbucket.org/2.0/users/{account}", "uri_pretty": "https://bitbucket.org/{account}", "e_code": 200, "e_string": "display_name", "m_code": 404, "m_string": "error", "cat": "coding"},
        {"name": "PyPI", "uri_check": "https://pypi.org/user/{account}/", "e_code": 200, "e_string": "profile-section", "m_code": 404, "m_string": "Page Not Found", "cat": "coding"},
        {"name": "npm", "uri_check": "https://registry.npmjs.org/-/v1/search?text=maintainer:{account}&size=1", "uri_pretty": "https://www.npmjs.com/~{account}", "e_code": 200, "e_string": "\"package\"", "m_code": 200, "m_string": "\"total\":0", "cat": "coding"},
        {"name": "Docker Hub", "uri_check": "https://hub.docker.com/v2/users/{account}/", "uri_pretty": "https://hub.docker.com/u/{account}", "e_code": 200, "e_string": "date_joined", "m_code": 404, "m_string": "not found", "cat": "coding"},
        {"name": "HackerNews", "uri_check": "https://hacker-news.firebaseio.com/v0/user/{account}.json", "uri_pretty": "https://news.ycombinator.com/user?id={account}", "e_code": 200, "e_string": "\"id\":", "m_code": 200, "m_string": "null", "cat": "tech"},
        {"name": "Dev.to", "uri_check": "https://dev.to/api/users/by_username?url={account}", "uri_pretty": "https://dev.to/{account}", "e_code": 200, "e_string": "\"username\":", "m_code": 404, "m_string": "Not Found", "cat": "tech"},
        {"name": "CodePen", "uri_check": "https://codepen.io/{account}", "e_code": 200, "e_string": "CodePen", "m_code": 404, "m_string": "404", "cat": "coding"},
        {"name": "Replit", "uri_check": "https://replit.com/@{account}", "e_code": 200, "e_string": "@{account}", "m_code": 404, "m_string": "Not Found", "cat": "coding"},
        {"name": "HuggingFace", "uri_check": "https://huggingface.co/api/users/{account}/overview", "uri_pretty": "https://huggingface.co/{account}", "e_code": 200, "e_string": "\"user\":", "m_code": 404, "m_string": "error", "cat": "tech"},
        {"name": "Keybase", "uri_check": "https://keybase.io/_/api/1.0/user/lookup.json?usernames={account}", "uri_pretty": "https://keybase.io/{account}", "e_code": 200, "e_string": "\"basics\":", "m_code": 200, "m_string": "\"them\":[null]", "cat": "tech"},
        {"name": "Reddit", "uri_check": "https://www.reddit.com/user/{account}/about.json", "uri_pretty": "https://www.reddit.com/user/{account}", "e_code": 200, "e_string": "\"subreddit\":", "m_code": 404, "m_string": "Not Found", "cat": "social"},
        {"name": "Mastodon.social", "uri_check": "https://mastodon.social/api/v1/accounts/lookup?acct={account}", "uri_pretty": "https://mastodon.social/@{account}", "e_code": 200, "e_string": "\"username\":", "m_code": 404, "m_string": "Record not found", "cat": "social"},
        {"name": "Bluesky", "uri_check": "https://public.api.bsky.app/xrpc/app.bsky.actor.getProfile?actor={account}.bsky.social", "uri_pretty": "https://bsky.app/profile/{account}.bsky.social", "e_code": 200, "e_string": "\"handle\":", "m_code": 400, "m_string": "Profile not found", "cat": "social"},
        {"name": "Medium", "uri_check": "https://medium.com/@{account}", "e_code": 200, "e_string": "medium.com/@", "m_code": 404, "m_string": "PAGE NOT FOUND", "cat": "creative"},
        {"name": "Substack", "uri_check": "https://{account}.substack.com", "e_code": 200, "e_string": "substack", "m_code": 404, "m_string": "Not Found", "cat": "creative"},
        {"name": "Behance", "uri_check": "https://www.behance.net/{account}", "e_code": 200, "e_string": "behance.net", "m_code": 404, "m_string": "Oops", "cat": "creative"},
        {"name": "Dribbble", "uri_check": "https://dribbble.com/{account}", "e_code": 200, "e_string": "dribbble", "m_code": 404, "m_string": "Whoops", "cat": "creative"},
        {"name": "Flickr", "uri_check": "https://www.flickr.com/people/{account}/", "e_code": 200, "e_string": "flickr.com", "m_code": 404, "m_string": "Page Not Found", "cat": "creative"},
        {"name": "Wikimedia", "uri_check": "https://en.wikipedia.org/w/api.php?action=query&list=users&ususers={account}&format=json", "uri_pretty": "https://en.wikipedia.org/wiki/User:{account}", "e_code": 200, "e_string": "\"userid\":", "m_code": 200, "m_string": "\"missing\":", "cat": "community"},
        {"name": "Lichess", "uri_check": "https://lichess.org/api/user/{account}", "uri_pretty": "https://lichess.org/@/{account}", "e_code": 200, "e_string": "\"username\":", "m_code": 404, "m_string": "Not found", "cat": "gaming"},
        {"name": "Chess.com", "uri_check": "https://api.chess.com/pub/player/{account}", "uri_pretty": "https://www.chess.com/member/{account}", "e_code": 200, "e_string": "\"username\":", "m_code": 404, "m_string": "not found", "cat": "gaming"},
        {"name": "Scratch", "uri_check": "https://api.scratch.mit.edu/users/{account}", "uri_pretty": "https://scratch.mit.edu/users/{account}", "e_code": 200, "e_string": "\"username\":", "m_code": 404, "m_string": "NotFound", "cat": "community"},
        {"name": "Linktree", "uri_check": "https://linktr.ee/{account}", "e_code": 200, "e_string": "linktr.ee", "m_code": 404, "m_string": "The page you’re looking for", "cat": "social"}
      ]
    }
    """.trimIndent()

    val sherlockJson: String = """
    {
      "GitHub": {"errorType": "status_code", "url": "https://www.github.com/{}"},
      "GitLab": {"errorType": "message", "errorMsg": "Sign in", "url": "https://gitlab.com/{}"},
      "PyPI": {"errorType": "status_code", "url": "https://pypi.org/user/{}"},
      "Dev.to": {"errorType": "status_code", "url": "https://dev.to/{}"},
      "HackerNews": {"errorType": "message", "errorMsg": "No such user.", "url": "https://news.ycombinator.com/user?id={}"},
      "Medium": {"errorType": "status_code", "url": "https://medium.com/@{}"},
      "Keybase": {"errorType": "status_code", "url": "https://keybase.io/{}"},
      "Lichess": {"errorType": "status_code", "url": "https://lichess.org/@/{}"},
      "Chess.com": {"errorType": "status_code", "url": "https://www.chess.com/member/{}"},
      "Scratch": {"errorType": "status_code", "url": "https://scratch.mit.edu/users/{}"},
      "SourceForge": {"errorType": "status_code", "url": "https://sourceforge.net/u/{}/profile"},
      "Launchpad": {"errorType": "status_code", "url": "https://launchpad.net/~{}"},
      "RubyGems": {"errorType": "status_code", "url": "https://rubygems.org/profiles/{}"},
      "SlideShare": {"errorType": "status_code", "url": "https://www.slideshare.net/{}"},
      "Archive.org": {"errorType": "message", "errorMsg": "cannot find account", "url": "https://archive.org/details/@{}"},
      "Pastebin": {"errorType": "status_code", "url": "https://pastebin.com/u/{}"},
      "ProductHunt": {"errorType": "status_code", "url": "https://www.producthunt.com/@{}"},
      "Vimeo": {"errorType": "status_code", "url": "https://vimeo.com/{}"},
      "SoundCloud": {"errorType": "status_code", "url": "https://soundcloud.com/{}"},
      "Gitee": {"errorType": "status_code", "url": "https://gitee.com/{}"}
    }
    """.trimIndent()

    val maigretJson: String = """
    {
      "sites": {
        "GitHub": {"url": "https://github.com/{username}", "urlProbe": "https://api.github.com/users/{username}", "checkType": "message", "presenseStrs": ["\"login\":"], "absenceStrs": ["Not Found"], "tags": ["coding"]},
        "GitLab": {"url": "https://gitlab.com/{username}", "urlProbe": "https://gitlab.com/api/v4/users?username={username}", "checkType": "message", "presenseStrs": ["\"username\":"], "absenceStrs": ["[]"], "tags": ["coding"]},
        "Kaggle": {"url": "https://www.kaggle.com/{username}", "checkType": "status_code", "tags": ["data"]},
        "Hackaday": {"url": "https://hackaday.io/{username}", "checkType": "status_code", "tags": ["tech"]},
        "DockerHub": {"url": "https://hub.docker.com/u/{username}", "urlProbe": "https://hub.docker.com/v2/users/{username}/", "checkType": "message", "presenseStrs": ["date_joined"], "absenceStrs": ["not found"], "tags": ["coding"]},
        "Mastodon.social": {"url": "https://mastodon.social/@{username}", "urlProbe": "https://mastodon.social/api/v1/accounts/lookup?acct={username}", "checkType": "message", "presenseStrs": ["\"acct\":"], "absenceStrs": ["Record not found"], "tags": ["social"]},
        "Bluesky": {"url": "https://bsky.app/profile/{username}.bsky.social", "urlProbe": "https://public.api.bsky.app/xrpc/app.bsky.actor.getProfile?actor={username}.bsky.social", "checkType": "message", "presenseStrs": ["\"did\":"], "absenceStrs": ["Profile not found"], "tags": ["social"]},
        "Habr": {"url": "https://habr.com/en/users/{username}/", "checkType": "status_code", "tags": ["tech"]},
        "Codeforces": {"url": "https://codeforces.com/profile/{username}", "urlProbe": "https://codeforces.com/api/user.info?handles={username}", "checkType": "message", "presenseStrs": ["\"status\":\"OK\""], "absenceStrs": ["\"status\":\"FAILED\""], "tags": ["coding"]},
        "Exercism": {"url": "https://exercism.org/profiles/{username}", "checkType": "status_code", "tags": ["coding"]},
        "Gravatar": {"url": "https://en.gravatar.com/{username}", "urlProbe": "https://en.gravatar.com/{username}.json", "checkType": "message", "presenseStrs": ["\"entry\":"], "absenceStrs": ["User not found"], "tags": ["profile"]},
        "TryHackMe": {"url": "https://tryhackme.com/p/{username}", "urlProbe": "https://tryhackme.com/api/user/exist/{username}", "checkType": "message", "presenseStrs": ["\"success\":true"], "absenceStrs": ["\"success\":false"], "tags": ["security"]},
        "crates.io": {"url": "https://crates.io/users/{username}", "urlProbe": "https://crates.io/api/v1/users/{username}", "checkType": "message", "presenseStrs": ["\"user\":"], "absenceStrs": ["Not Found"], "tags": ["coding"]},
        "Packagist": {"url": "https://packagist.org/users/{username}/", "checkType": "status_code", "tags": ["coding"]},
        "OpenStreetMap": {"url": "https://www.openstreetmap.org/user/{username}", "checkType": "status_code", "tags": ["mapping"]},
        "Flickr": {"url": "https://www.flickr.com/people/{username}/", "checkType": "status_code", "tags": ["creative"]},
        "Telegram Channel": {"url": "https://t.me/{username}", "checkType": "message", "presenseStrs": ["tgme_page_title"], "absenceStrs": ["If you have <strong>Telegram</strong>, you can contact"], "tags": ["social"]},
        "Instructables": {"url": "https://www.instructables.com/member/{username}/", "checkType": "status_code", "tags": ["diy"]}
      }
    }
    """.trimIndent()
}

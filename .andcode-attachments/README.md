# CampusOne ultimate UI/UX package

Sab kuch ek zip me: Phases 0-6 ka code, tested refactor scripts, guides, aur dusre AI agent ke liye ready prompt.

```
AGENT_PROMPT.md              <- ye poora file apne AI agent ko paste karo (sabse pehle)
docs/AGENT_GUIDE_P0-3.md     <- shell, Home, components (hand-apply, exact snippets)
docs/AGENT_GUIDE_P4-6.md     <- More hub, lists/copy/strings, predictive back, collapsing titles, shared element
phase0-3/code/ui/...         <- Kotlin files (motion system, bottom bar, ring, Home hero, splash/sign-in, fonts)
phase4/tools, phase4/reference
phase5/tools, phase5/res     <- list motion, copy cleanup, attendance strings (en + hi)
phase6/code, phase6/tools    <- predictive back, header collapse, notice shared transition
common/ktscan.py             <- Kotlin-aware scanner used by the scripts
```

Order: Phase 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6. Har step ke baad build + commit.

Honest status: scripts real source par chalaye gaye hain (Phase 4, 5, 6 ek ke baad ek, sab files brace-balanced).
Kotlin **compile nahi hua** (Android SDK sandbox me nahi tha), isliye pehle build par chhote import/API fixes expected hain.

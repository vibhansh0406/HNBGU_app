# CampusOne (campusone-hnbgu.vercel.app / campusone-gray.vercel.app): jury score
Estimate, not affiliated with Awwwards. Self-score from evidence only (no subagent in this session), from 1 page on 2026-12-18. Not independent.

**The idea, as the critic read it:** A hill-campus student app presented like a product launch — mountains, a phone in the valley mist, and every campus need (notices, classes, attendance) folded into one calm green world.
**Critic overall: 6.7** (0.4 Design + 0.3 Usability + 0.2 Creativity + 0.1 Content, on the critic's strict scale)
**Jury estimate: about 7.8** (critic + 1.1, measured on two recent Sites of the Day)
**Band, from the estimate:** Site of the Day range (7.2 and up)

| Criterion | Score | Evidence |
|---|---|---|
| Design (40%) | 7.0 | d-01-hero: strong type system + mountain identity, composed hero; d-04-scroll: dark Experience section with phone state carousel is deliberate. Minus: floating cards occlude phone UI text (attendance card covers "Next class"); many competing hero elements (cards, sample tag, pause button, scroll cue). |
| Usability (30%) | 6.0 | Nav clear (5 items + toggle, m-01 hamburger composed), skip link first, focus visible. Minus: mobile LCP 4932ms throttled (mobile.vitals), mobile scrollFps 14, EN toggle + Pause buttons have no hover response (hover.noHoverChange h-01/h-02). |
| Creativity (20%) | 7.0 | Mountain/valley visual language is specific to a Garhwal hill campus and could not move to any other brand unchanged (d-01, d-04). Minus: floating glass cards around a phone is a known 2024 trope. |
| Content (10%) | 7.0 | Specific, honest copy; sample data is labelled ("App preview · Sample data", r-01/d-01). Minus: hero subcopy and persona ("Good morning, Aryan") are generic; audit flags generic scroll-cue copy "Scroll to explore". |

| Developer | Score | Evidence |
|---|---|---|
| Semantics/SEO | 6 | audit.txt: 0 FAIL; WARNs: no robots.txt, no sitemap, 404 page has no h1, generic scroll cue copy. One h1, title present (report.json). |
| Animations/Transitions | 6 | desktop.idleMotion true with a Pause control (good), reduced.moving false. Minus: h-01/h-02 primary hovers no-change; h-03/h-04 arrows colorOnly; mobile scrollFps 14. |
| Accessibility | 6 | axe: 0 violations, 0 serious; skipLinkFirst true; noVisibleFocus empty. Minus: contrastNeedsReview 116; smallTargets under 24px ("Join Early Access" 104x20, "View GitHub release" 146x19); reduced.hiddenText 3. |
| WPO | 5 | audit: heaviest page ~56 KB gz, CLS 0.002 desktop / 0 mobile — excellent weight. Minus: mobile LCP 4932ms and loadMs 5592 throttled; desktop LCP 4096ms (mobile.vitals / desktop.vitals). |
| Responsive | 7 | overflowX false both; m-01 mobile hero is composed, not squished; hamburger present. Minus: smallTargets below 24px height on mobile too. |
| Markup/Meta-data | 6 | audit: 0 FAIL in area; title/description present. Only one page crawled (--max 10 quick look), so coverage is thin. |

## Fixes, most score first
1. [WPO/Usability] mobile.vitals.lcpMs 4932: the LCP element is the hero visual (div.mountains). Compress/preload it and cut hero media weight so throttled mobile LCP lands under 2.5s.
2. [Usability/Animations] h-01/h-02: EN toggle and Pause motion buttons show no hover change. Give both a background/press treatment in the site's own motion language, not color alone.
3. [Accessibility] smallTargets: "Join Early Access" (104x20) and "View GitHub release" (146x19) are under 24px tall. Raise both to at least 44px hit height on mobile.
4. [Design] d-01-hero: floating Attendance/Next class cards cover phone UI text. Move them outward or shrink so no phone content sits underneath.
5. [Semantics/SEO] audit.txt WARNs: add robots.txt and sitemap.xml; give the 404 page an h1 and a way back in the site voice.
6. [Content] audit.txt WARN: replace generic "Scroll to explore" cue copy with specific text or remove the cue.
7. [Accessibility] a11y.contrastNeedsReview 116: manually verify muted text on tinted backgrounds (notices, captions) reaches 4.5:1.
8. [Accessibility] reduced.hiddenText 3: three text blocks vanish under reduced motion (r-01/r-02) — keep text visible and stop only the motion.

## Measured
Desktop loadMs 4355, LCP 4096ms, CLS 0.002, scrollFps 48. Mobile (throttled) loadMs 5592, LCP 4932ms, CLS 0, scrollFps 14. Axe: 0 violations, 0 serious, 116 contrast-needs-review. OverflowX false both. Hover: 2 no-change primaries, 2 colorOnly. Audit: 0 FAIL, 4 WARN, heaviest page ~56 KB gz.

Not scored: anything stills can't show (how motion feels, sound).

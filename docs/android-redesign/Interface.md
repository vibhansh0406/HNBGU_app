# CampusOne interface review

This pass starts at [b0a971f](https://github.com/vibhansh0406/HNBGU_app/commit/b0a971f3641aea4e400266f9beba156b68117e3b). The app has two audiences. A student with one hand free needs a room, a deadline or a file. A member of staff needs to distinguish pending work from a published record. Both need to recognise stale data.

## Layout decisions before implementation

| Surface | What got in the way | Reading and interaction order |
| --- | --- | --- |
| Home | A timetable, announcements and shortcuts had similar weight. Attendance could be several screens down. | Keep the campus identity. Lead with the local date, greeting and scope. One Evergreen block puts start and finish to the left of the subject and room. Its lower edge reveals the day. Then show one important notice and attendance advice. Put the attendance summary and study shortcuts in the second column on tablets. |
| Attendance | The 380 dp inner width cutoff made the ring and status stack even on common phones. Small controls grew taller after selection. | Use one numeric reading with an adjacent attended count, plain advice and a scale with a target mark. Keep the target controls and today's register close. Let labels determine when actions wrap. |
| Schedule | Every slot was an outlined rectangle. A cancelled slot could still receive the live fill. | Align start and finish in a quiet column. Keep a thin rule between ordinary classes. Reserve emphasis for current and next. Changed status takes precedence over the clock. |
| Notices | A file-shaped button opened the body. Labels, priority badges and borders competed with titles. | Keep category, pin and read state together. Use a dated list with a dedicated PDF action. Save, more options and long press have separate roles. Keep a failed download recoverable on the detail screen. |
| More | Profile and search were offered several times before the useful destinations. | Show one profile row and one search field. Align study and campus counts in a second column when there is room. Preserve account, sign-out and permitted staff routes. |
| Staff | Management lists, totals and access controls used indistinct hierarchy. | Group related actions, preserve permission checks and keep count and label together. Disabled or absent features must not look actionable. |

## Design cues and limits

- [Anthropic’s frontend guide](https://claude.com/resources/articles/improving-frontend-design-through-skills) and [OpenAI’s frontend guidance](https://developers.openai.com/api/docs/guides/latest-model) suggest naming the visual decisions. Here the reference is the university register. Align times, dates and counts across screens. Use the bundled type families and the actual CampusOne mark.
- [Impeccable](https://github.com/pbakaus/impeccable) informed the critique pass. Remove repeated containers, overlapping controls and labels that do not tell the student where a tap leads.
- [Google Design](https://design.google/library/expressive-material-design-google-research) informed the use of grouping and a single high-contrast focal point. [Android adaptive layouts](https://developer.android.com/develop/adaptive-apps/guides/canonical-layouts) informed the paired agenda and detail views.
- [Compose accessibility](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) and [semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics) guide 48 dp targets, parent actions and navigable headings. [Animation](https://developer.android.com/develop/ui/compose/animation/composables-modifiers) follows the state change. Keep text exact while the position or fill moves. With reduced motion, update immediately.
- UX Pilot supplied a flow sketch. Preserve cached content with a retry alongside it, and dismiss a PDF to its notice before returning to the feed. These choices follow CampusOne’s actual data and back stack. Mobbin returned a paid access requirement, so no Mobbin screens informed this work.

## Review contract

Trace a normal day, a cancelled class, a changed room, no records, an overdue assignment and a saved notice offline. Repeat in Hindi, dark mode and larger type. The app's existing profile, role checks, ViewModels and data stores supply every live value. No new remote fetch, invented availability, account or notification channel is required for the layout.

## Corrections from rendered screens

- The compact header clipped the full university name. Use the campus short name on phones and retain the full value for assistive technology.
- The Manrope file starts at 200. The first API 35 test renders showed that weight even on bold headings. The display family now uses 600 and 700 instances built from the existing bundled font using fontTools. The existing Manrope OFL notice applies.
- The calendar destination was beyond the visible edge of the timetable tab row at 390dp. The five modes now use their measured label widths and move to another line when necessary.
- In the 360 dp Hindi view at 130% text size, the last filter was beyond the right edge. Notice filters now wrap.
- A failed PDF request previously showed two Retry actions and suggested no app could open the attachment. A single action now stays below the notice title. It shows progress, reports a download failure and offers Retry in place. Long text stays below the action, including in translated notices.
- A club follow action changes the notification subscription. It is available even with no email on the listing. It makes no claim about joining a society. Club and event approvals are one-way actions. The two inactive add buttons had no handlers and were removed.
- Notices and More retain the signed-in route and role checks. The rendering functions can take a synthetic student state without creating a signed-in session.

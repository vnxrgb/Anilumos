# Book Mode and page transitions

Reader settings → Pages now offers Book mode and Page curl, Slide or Instant. Slide remains the default for new installations; the previous animation preference is migrated. Book mode uses a single page on narrow windows, two pages on large windows and a physical vertical fold/hinge when Jetpack WindowManager reports one. Paired artwork aligns toward the spine. Foldable cover/inner displays and rotation regroup existing page indices rather than restarting the chapter.

Page curl is an experimental GPU-rendered curved-edge and paper-shadow transition driven by the existing Compose pager's live drag fraction. It reveals the actual adjacent page and reverses on cancelled swipes. This first version is a stylized curved sheet rather than a full textured 3D paper mesh. Horizontal RTL/LTR paging works in portrait or landscape; vertical-paged mode uses the existing slide when curl is selected. Webtoon scrolling is unchanged. Magnifier mode uses normal page transitions. Instant mode uses the existing zoom arbitration and commits a single ordinary swipe without an animated jump.

Physical foldable and tablet testing, gesture cancellation, page orientation and frame pacing are required before stable release. Automated geometry tests cover hinge bounds, width fallback and drag continuity. No stable release is triggered by this change.

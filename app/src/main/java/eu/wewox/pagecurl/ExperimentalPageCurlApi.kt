// Upstream: Oleksandr Balan, PageCurl v1.5.1, Apache-2.0. See licenses/pagecurl/LICENSE.
package eu.wewox.pagecurl

/**
 * Used for annotating experimental page curl API that is likely to change or be removed in the future.
 */
// Keep the opt-in marker in bytecode, not at runtime, as required by AndroidX lint.
@Retention(AnnotationRetention.BINARY)
@RequiresOptIn(
    "This API is experimental and is likely to change or to be removed in the future."
)
public annotation class ExperimentalPageCurlApi

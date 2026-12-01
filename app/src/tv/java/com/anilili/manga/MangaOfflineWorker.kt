package com.anilili.manga
import android.content.Context
internal fun mangaOfflineSupported(): Boolean = false
internal fun scheduleMangaOffline(context: Context, store: MangaOfflineStore, manga: MangaTitle, chapter: MangaChapter, wifi: Boolean) = Unit
internal fun pauseMangaOffline(context: Context, store: MangaOfflineStore, key: String) = Unit
internal fun deleteMangaOffline(context: Context, store: MangaOfflineStore, key: String) = Unit
internal suspend fun openMangaOfflineOnline(): MangaSource = error("Mobile offline reader only")

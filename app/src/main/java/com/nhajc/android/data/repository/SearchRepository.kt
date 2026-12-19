package com.nhajc.android.data.repository

import com.nhajc.android.data.model.ItemType
import com.nhajc.android.data.model.SearchItem
import com.nhajc.android.data.model.Slice

interface SearchRepository {
    suspend fun search(query: String, category: ItemType? = null, page: Int = 0, size: Int = 20): Slice<SearchItem>
}

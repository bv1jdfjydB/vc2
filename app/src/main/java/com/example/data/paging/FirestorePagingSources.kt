package com.example.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.data.local.entities.SocialPostEntity
import com.example.service.FirestoreService
import com.example.ui.components.PostComment
import com.google.firebase.firestore.DocumentSnapshot

/**
 * Paging 3 PagingSource for paginated Cloud Firestore public posts feed.
 */
class FirestorePostsPagingSource(
    private val firestoreService: FirestoreService
) : PagingSource<DocumentSnapshot, SocialPostEntity>() {

    override fun getRefreshKey(state: PagingState<DocumentSnapshot, SocialPostEntity>): DocumentSnapshot? = null

    override suspend fun load(params: LoadParams<DocumentSnapshot>): LoadResult<DocumentSnapshot, SocialPostEntity> {
        return try {
            val result = firestoreService.fetchPostsPage(
                pageSize = params.loadSize.coerceIn(5, 40),
                lastDocument = params.key
            )
            LoadResult.Page(
                data = result.items,
                prevKey = null,
                nextKey = result.lastDocument
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}

/**
 * Paging 3 PagingSource for paginated comments under `social_posts/{postId}/comments`.
 */
class FirestoreCommentsPagingSource(
    private val firestoreService: FirestoreService,
    private val postId: String
) : PagingSource<DocumentSnapshot, PostComment>() {

    override fun getRefreshKey(state: PagingState<DocumentSnapshot, PostComment>): DocumentSnapshot? = null

    override suspend fun load(params: LoadParams<DocumentSnapshot>): LoadResult<DocumentSnapshot, PostComment> {
        if (postId.isBlank()) {
            return LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
        }
        return try {
            val result = firestoreService.fetchPostCommentsPage(
                postId = postId,
                pageSize = params.loadSize.coerceIn(5, 50),
                lastDocument = params.key
            )
            LoadResult.Page(
                data = result.items,
                prevKey = null,
                nextKey = result.lastDocument
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}

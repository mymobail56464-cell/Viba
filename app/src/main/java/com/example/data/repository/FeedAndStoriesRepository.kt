package com.example.data.repository

import com.example.data.appwrite.AppwriteClient
import com.example.data.appwrite.AppwriteJsonMapper
import com.example.data.appwrite.AppwriteQuery
import com.example.data.model.FeedPost
import com.example.data.model.PostComment
import com.example.data.model.PublicProfile
import com.example.data.model.StoryItem
import com.example.localization.InternationalSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

class FeedAndStoriesRepository(
    private val appwrite: AppwriteClient
) {
    private suspend fun hydratePostCounts(posts: List<FeedPost>): List<FeedPost> {
        if (posts.isEmpty()) return posts
        val ids = posts.map { it.id }.distinct()
        val likesByPost = runCatching {
            val likesRes = appwrite.listDocuments(
                "post_likes",
                listOf(AppwriteQuery.equalAny("post_id", ids), AppwriteQuery.limit(500))
            )
            val arr = likesRes.optJSONArray("documents")
            val map = mutableMapOf<String, Long>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val pid = arr.optJSONObject(i)?.optString("post_id").orEmpty()
                    if (pid.isNotBlank()) map[pid] = (map[pid] ?: 0L) + 1L
                }
            }
            map
        }.getOrDefault(emptyMap())

        val commentsByPost = runCatching {
            val commentsRes = appwrite.listDocuments(
                "post_comments",
                listOf(AppwriteQuery.equalAny("post_id", ids), AppwriteQuery.limit(500))
            )
            val arr = commentsRes.optJSONArray("documents")
            val map = mutableMapOf<String, Long>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val pid = arr.optJSONObject(i)?.optString("post_id").orEmpty()
                    if (pid.isNotBlank()) map[pid] = (map[pid] ?: 0L) + 1L
                }
            }
            map
        }.getOrDefault(emptyMap())

        return posts.map { post ->
            post.copy(
                likesCount = likesByPost[post.id] ?: post.likesCount,
                commentsCount = commentsByPost[post.id] ?: post.commentsCount
            )
        }
    }

    fun observePublicPosts(pageLimit: Long = 20L): Flow<List<FeedPost>> =
        appwrite.observeCollection("posts", "post_likes", "post_comments", pollIntervalMs = 10_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "posts",
                listOf(
                    AppwriteQuery.equal("visibility", "public"),
                    AppwriteQuery.orderDesc("\$createdAt"),
                    AppwriteQuery.limit(pageLimit)
                )
            )
            val posts = AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toFeedPost)
            hydratePostCounts(posts)
        }

    fun observeUserPosts(userId: String): Flow<List<FeedPost>> =
        appwrite.observeCollection("posts", "post_likes", "post_comments", pollIntervalMs = 10_000L) {
            val viewerUid = appwrite.requireUserId()
            val queries = mutableListOf(
                AppwriteQuery.equal("author_id", userId),
                AppwriteQuery.orderDesc("\$createdAt"),
                AppwriteQuery.limit(20)
            )
            if (viewerUid != userId) {
                queries.add(AppwriteQuery.equal("visibility", "public"))
            }
            val res = appwrite.listDocuments("posts", queries)
            val posts = AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toFeedPost)
            hydratePostCounts(posts)
        }

    fun observeStories(limitCount: Long = 25L): Flow<List<StoryItem>> =
        appwrite.observeCollection("stories", "story_reactions", pollIntervalMs = 10_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "stories",
                listOf(
                    AppwriteQuery.equal("visibility", "public"),
                    AppwriteQuery.orderDesc("\$createdAt"),
                    AppwriteQuery.limit(limitCount)
                )
            )
            val stories = AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toStoryItem)
            if (stories.isEmpty()) return@observeCollection stories
            val ids = stories.map { it.id }.distinct()
            val reactionsByStory = runCatching {
                val rRes = appwrite.listDocuments(
                    "story_reactions",
                    listOf(AppwriteQuery.equalAny("story_id", ids), AppwriteQuery.limit(500))
                )
                val arr = rRes.optJSONArray("documents")
                val map = mutableMapOf<String, Long>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val sid = arr.optJSONObject(i)?.optString("story_id").orEmpty()
                        if (sid.isNotBlank()) map[sid] = (map[sid] ?: 0L) + 1L
                    }
                }
                map
            }.getOrDefault(emptyMap())
            stories.map { story ->
                story.copy(reactionsCount = reactionsByStory[story.id] ?: story.reactionsCount)
            }
        }

    fun observeComments(postId: String): Flow<List<PostComment>> =
        appwrite.observeCollection("post_comments", pollIntervalMs = 5_000L) {
            appwrite.requireUserId()
            val res = appwrite.listDocuments(
                "post_comments",
                listOf(
                    AppwriteQuery.equal("post_id", postId),
                    AppwriteQuery.equal("post_visibility", "public"),
                    AppwriteQuery.orderAsc("\$createdAt"),
                    AppwriteQuery.limit(50)
                )
            )
            AppwriteJsonMapper.mapDocuments(res, AppwriteJsonMapper::toPostComment)
        }

    suspend fun createPost(
        author: PublicProfile,
        caption: String,
        mediaType: String,
        mediaUrl: String,
        thumbnailUrl: String = "",
        visibility: String = "public"
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val payload = JSONObject()
                .put("author_id", uid)
                .put("author_name", author.displayName.take(60))
                .put("author_biva_id", author.bivaId.take(24))
                .put("author_verified", author.verified)
                .put("author_founder", author.founder)
                .put("caption", caption.trim().take(1000))
                .put("media_type", mediaType)
                .put("media_url", mediaUrl.take(1500))
                .put("thumbnail_url", thumbnailUrl.take(1500))
                .put("visibility", visibility)
                .put("likes_count", 0L)
                .put("comments_count", 0L)
            val perms = listOf(
                if (visibility == "public") "read(\"users\")" else "read(\"user:$uid\")",
                "update(\"user:$uid\")",
                "delete(\"user:$uid\")"
            )
            appwrite.createDocument(collectionId = "posts", data = payload, permissions = perms)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> = try {
        appwrite.requireUserId()
        appwrite.deleteDocument("posts", postId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleLikePost(post: FeedPost): Result<Boolean> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val likeId = "lk_${InternationalSupport.sha256Hex("${uid}_${post.id}").take(30)}"
            val existing = appwrite.getDocumentOrNull("post_likes", likeId)
            if (existing != null) {
                appwrite.deleteDocument("post_likes", likeId)
                Result.success(false)
            } else {
                appwrite.createDocument(
                    collectionId = "post_likes",
                    documentId = likeId,
                    data = JSONObject()
                        .put("post_id", post.id)
                        .put("liker_uid", uid),
                    permissions = listOf(
                        "read(\"users\")",
                        "delete(\"user:$uid\")"
                    )
                )
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addComment(post: FeedPost, author: PublicProfile, text: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        val clean = text.trim().take(500)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Comment cannot be empty"))
        return try {
            appwrite.createDocument(
                collectionId = "post_comments",
                data = JSONObject()
                    .put("post_id", post.id)
                    .put("author_id", uid)
                    .put("author_name", author.displayName.take(60))
                    .put("author_biva_id", author.bivaId.take(24))
                    .put("text", clean)
                    .put("post_visibility", post.visibility),
                permissions = listOf(
                    if (post.visibility == "public") "read(\"users\")" else "read(\"user:${post.authorId}\")",
                    "read(\"user:$uid\")",
                    "update(\"user:$uid\")",
                    "delete(\"user:$uid\")"
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishStory(
        author: PublicProfile,
        caption: String,
        mediaType: String,
        mediaUrl: String = "",
        backgroundHex: String = "#162466",
        visibility: String = "public"
    ): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val payload = JSONObject()
                .put("author_id", uid)
                .put("author_name", author.displayName.take(60))
                .put("author_biva_id", author.bivaId.take(24))
                .put("author_verified", author.verified)
                .put("author_founder", author.founder)
                .put("caption", caption.trim().take(300))
                .put("media_type", mediaType)
                .put("media_url", mediaUrl.take(1500))
                .put("background_hex", backgroundHex.take(16))
                .put("visibility", visibility)
                .put("reactions_count", 0L)
            val perms = listOf(
                if (visibility == "public") "read(\"users\")" else "read(\"user:$uid\")",
                "update(\"user:$uid\")",
                "delete(\"user:$uid\")"
            )
            appwrite.createDocument(collectionId = "stories", data = payload, permissions = perms)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reactToStory(story: StoryItem, senderName: String, emoji: String): Result<Unit> {
        val uid = appwrite.currentUserId() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val reactionId = "sr_${InternationalSupport.sha256Hex("${uid}_${story.id}").take(30)}"
            appwrite.upsertDocument(
                collectionId = "story_reactions",
                documentId = reactionId,
                data = JSONObject()
                    .put("story_id", story.id)
                    .put("reactor_uid", uid)
                    .put("emoji", emoji.take(16)),
                permissions = listOf(
                    "read(\"users\")",
                    "update(\"user:$uid\")",
                    "delete(\"user:$uid\")"
                )
            )
            if (story.authorId != uid) {
                runCatching {
                    appwrite.createDocument(
                        collectionId = "notifications",
                        data = JSONObject()
                            .put("recipient_id", story.authorId)
                            .put("sender_id", uid)
                            .put("sender_name", senderName.take(60))
                            .put("type", "story_reaction")
                            .put("title", "Story Reaction")
                            .put("body", "$senderName reacted $emoji to your story")
                            .put("reference_id", story.id)
                            .put("read", false),
                        permissions = listOf(
                            "read(\"user:${story.authorId}\")",
                            "read(\"user:$uid\")",
                            "update(\"user:${story.authorId}\")",
                            "delete(\"user:${story.authorId}\")"
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = try {
        appwrite.requireUserId()
        appwrite.deleteDocument("stories", storyId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

package io.github.sammynashed.emran.data.posts

/**
 * Posts site API — the single place the posts URL lives, so a domain
 * change is one edit here and nowhere else.
 *
 * The posts site (built in parallel with this screen) serves the list at
 * GET /api/posts. No secret lives here: the endpoint is public, read-only.
 */
object PostsConfig {
    const val POSTS_API_URL = "https://ahmadi-posts.vercel.app/api/posts"
}

package io.github.sammynashed.emran.data.posts

/**
 * Posts site API — the single place the posts URL lives, so a domain
 * change is one edit here and nowhere else.
 *
 * The posts site (built in parallel with this screen) serves the list at
 * GET /api/posts. No secret lives here: the endpoint is public, read-only.
 *
 * Engagement (likes / comments) goes through Supabase directly for
 * reads and inserts (see PostsEngageApi) — the anon key is client-safe,
 * exactly like the help chat's. The one thing anon cannot do is DELETE,
 * so unliking goes through POST /api/engage on the posts site, which
 * deletes with the server-side service key.
 */
object PostsConfig {
    const val POSTS_API_URL = "https://ahmadi-posts.vercel.app/api/posts"

    /** The posts site root: post links are "$POSTS_SITE_URL/#post-<id>". */
    const val POSTS_SITE_URL = "https://ahmadi-posts.vercel.app"

    /** Unlike route (anon cannot delete): POST {action:"unlike", post_id, device_id}. */
    const val ENGAGE_API_URL = "https://ahmadi-posts.vercel.app/api/engage"
}

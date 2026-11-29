package dev.couchtv.phone

/**
 * When the TV's pages inside Livemote (Home settings, Arrange apps) should close and hand back to Livemote.
 * The TV's own web remote lives at "/", and Livemote replaces it: a link there ("Back to the remote" on Home
 * settings) or a closed sheet (Arrange apps, opened as "/#sheet=arrange") showed that old remote inside Livemote
 * (30 Nov 2026, reported on a real phone). Plain Kotlin, so WebPageRulesTest checks it on a computer.
 */
object WebPageRules {
    /** The TV's web remote itself: on this TV, path "/", and no sheet named in the fragment. */
    fun isOldRemote(url: String?, tv: String): Boolean {
        if (url == null || !TvAddress.isOnTv(url, tv)) return false
        val noFrag = url.substringBefore('#')
        val path = noFrag.removePrefix(tv.trimEnd('/')).substringBefore('?')
        if (path != "" && path != "/") return false
        val frag = url.substringAfter('#', "")
        return !Regex("(^|&)sheet=").containsMatchIn(frag)
    }

    /**
     * Run in the page once it loads: a sheet the remote shuts (its own history step comes off, App.jsx) asks
     * Livemote to close the page instead of leaving the old remote showing under it.
     */
    const val CLOSE_WHEN_SHEET_SHUTS =
        "(function(){if(window.__lmHook)return;window.__lmHook=1;" +
        "addEventListener('popstate',function(){var s=history.state;if(!s||!s.tvSheet)Livemote.close();});})()"
}

# TrailMesh GitHub Wiki — Import Package

This folder contains ready-to-publish Markdown pages for the TrailMesh repository wiki. It follows the four-engine register supplied by the team (E1 OS + Computer Networking, E2 Data Structures & Routing, E3 DBMS, E4 Mobile Application & UI).

## Important publishing note

These are wiki-ready page files, not proof that GitHub Wiki has already been updated. The GitHub connection available during preparation did not expose a Wiki management action, and attempts to write to the repository and the separate `.wiki` repository returned HTTP 404. Do not tell reviewers that pages were published until you can see them under the repository's **Wiki** tab.

## Publish to GitHub Wiki

1. Open https://github.com/AshishBevinakatti/Mini-project.
2. In repository **Settings → General → Features**, make sure **Wikis** is enabled (if you have repository admin access).
3. Open the **Wiki** tab and create/initialize the first page if GitHub prompts you.
4. Clone the wiki repository using GitHub's displayed clone URL. It is typically:

   `git clone https://github.com/AshishBevinakatti/Mini-project.wiki.git`

5. Copy all `.md` files from this package into the cloned wiki directory.
6. Commit and push the pages:

   ```bash
   git add *.md
   git commit -m "docs: add TrailMesh project wiki"
   git push
   ```

7. Refresh the Wiki home page and verify the page links.

GitHub Wiki page names are derived from the Markdown filenames. The links use GitHub Wiki `[[Page Name]]` syntax.

## Source snapshot

The source references are pinned to commit `b1f9d7caed440c6bd39928cb190c8972e9554860` (`chore(release): prepare TrailMesh v1.9.0`, 2026-11-22). If the main branch changes, update the links/line anchors against the latest source before using this package as long-term documentation.

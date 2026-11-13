package com.example.mini_project.map.catalog

import com.example.mini_project.map.model.OfflineRegion

object KarnatakaTrekCatalog {

    val REGIONS: List<OfflineRegion> = listOf(
        OfflineRegion(
            id = "karnataka_base",
            name = "Karnataka State (Overview)",
            description = "Statewide highway networks, district boundaries, and major topography (Zoom 6–10)",
            north = 18.45,
            south = 11.59,
            east = 78.58,
            west = 74.05,
            minZoom = 6,
            maxZoom = 10,
            estimatedTiles = 750,
            estimatedSizeMb = 12.5,
            isPredefined = true
        ),
        OfflineRegion(
            id = "kudremukh",
            name = "Kudremukh & Somawathi Falls",
            description = "Kudremukh Peak (1,894m), Shola forests, Samse ridge, and surrounding trails (Zoom 11–15)",
            north = 13.26,
            south = 13.08,
            east = 75.36,
            west = 75.18,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 1150,
            estimatedSizeMb = 18.0,
            isPredefined = true
        ),
        OfflineRegion(
            id = "kumara_parvatha",
            name = "Kumara Parvatha & Pushpagiri",
            description = "KP Peak (1,712m), Bhattara Mane trail, Girigadde, and dense Pushpagiri sanctuary (Zoom 11–15)",
            north = 12.74,
            south = 12.60,
            east = 75.76,
            west = 75.62,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 980,
            estimatedSizeMb = 15.5,
            isPredefined = true
        ),
        OfflineRegion(
            id = "tadiandamol_coorg",
            name = "Tadiandamol & Brahmagiri (Coorg)",
            description = "Highest peak in Coorg (1,748m), Nalknad Palace base, Kakkabe, and Brahmagiri range (Zoom 11–15)",
            north = 12.30,
            south = 12.12,
            east = 75.80,
            west = 75.55,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 1200,
            estimatedSizeMb = 19.0,
            isPredefined = true
        ),
        OfflineRegion(
            id = "netravati_peak",
            name = "Netravati Peak & Samse Valley",
            description = "Netravati peak trail, lush rolling green meadows, and mountain streams (Zoom 11–15)",
            north = 13.28,
            south = 13.18,
            east = 75.38,
            west = 75.26,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 720,
            estimatedSizeMb = 11.0,
            isPredefined = true
        ),
        OfflineRegion(
            id = "kodachadri",
            name = "Kodachadri & Hidlumane Falls",
            description = "Kodachadri Peak (1,343m), Hidlumane waterfall route, and dense Mookambika forest (Zoom 11–15)",
            north = 13.92,
            south = 13.80,
            east = 74.95,
            west = 74.82,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 850,
            estimatedSizeMb = 13.5,
            isPredefined = true
        ),
        OfflineRegion(
            id = "mullayanagiri",
            name = "Mullayanagiri & Baba Budangiri",
            description = "Highest peak in Karnataka (1,930m), Sitalayanagiri ridge walk, and coffee estate trails (Zoom 11–15)",
            north = 13.44,
            south = 13.34,
            east = 75.78,
            west = 75.66,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 780,
            estimatedSizeMb = 12.0,
            isPredefined = true
        ),
        OfflineRegion(
            id = "skandagiri_bangalore",
            name = "Skandagiri (Kalavara Durga)",
            description = "Night trek route, fortress ruins, and cloud-walk trails near Bangalore (Zoom 11–15)",
            north = 13.46,
            south = 13.38,
            east = 77.72,
            west = 77.64,
            minZoom = 11,
            maxZoom = 15,
            estimatedTiles = 540,
            estimatedSizeMb = 8.5,
            isPredefined = true
        )
    )
}

import QtQuick
import QtQuick.Controls.Basic

// Video cards, four big ones to a row (as on the Videos tab; fewer in a narrow window, so
// none is under 260 pixels): a folder's videos, or every video on the connected drives. A GridView only makes the cards on screen, so thousands stay quick.
// Anything above the cards (sections, folders) goes in `header`.
GridView {
    id: grid

    // Under each title: what the list is sorted by and how far in, or else where it is.
    // Off, just how far in (the folder's own videos, where "where" is the page itself).
    property bool detailed: false
    readonly property var app: ApplicationWindow.window
    readonly property real gap: 16
    // Cells are a card plus the gap after it, and start at the page padding.
    readonly property real gridWidth: width - 2 * Theme.pagePadding + gap
    readonly property int columns: Math.max(1, Math.min(4, Math.floor(gridWidth / (260 + gap))))
    readonly property real cardWidth: Math.floor(gridWidth / columns) - gap

    SmoothWheel { flickable: grid }

    clip: true
    // Cards scrolled off are handed the next row's video instead of being destroyed and
    // made again, so scrolling through thousands doesn't stutter.
    reuseItems: true
    cellWidth: Math.floor(gridWidth / columns)
    cellHeight: Math.round(cardWidth * 9 / 16) + 52 + 32
    boundsBehavior: Flickable.StopAtBounds

    // Down the right-hand side: a scroller that says where you are (the month, the letter…)
    // as you go. Over the grid rather than in it, so it stays put as the cards scroll.
    DateScroller {
        parent: grid
        flickable: grid
        x: grid.width - width - 2
        y: 4
        height: grid.height - 8
        // The first card at `y`, a little further down if a heading or folders are there.
        labelAt: y => {
            for (let dy = 4; dy < 400; dy += 40) {
                const cell = grid.itemAt(Theme.pagePadding + 10, y + dy);
                if (cell && cell.model !== undefined)
                    return cell.model.scrollLabel || "";
            }
            return "";
        }
    }

    // A video added or deleted leaves the cards on screen where they are.
    KeepPlace {
        view: grid
        model: grid.model
        // A VideoQuery's sort and filters (a folder's own list has none).
        picks: grid.model && grid.model.sort !== undefined
               ? [grid.model.sort, grid.model.length, grid.model.progress, grid.model.type, grid.model.resolution].join("|")
               : ""
        shownBy: (cell, index) => [{ key: cell.children[0].path, at: index }]
        indexNow: path => grid.model.indexOf(path)
    }

    delegate: Item {
        id: cell
        required property var model
        width: grid.cellWidth
        height: grid.cellHeight

        VideoCard {
            x: Theme.pagePadding
            width: grid.cardWidth
            path: cell.model.path
            title: cell.model.title
            subtitle: grid.detailed ? [cell.model.detail, cell.model.remainingText].filter(part => part).join("  •  ")
                                      || cell.model.subtitle
                                    : cell.model.remainingText
            thumbnail: cell.model.thumbnail
            loading: cell.model.thumbnailPending
            durationText: cell.model.durationText
            progress: cell.model.progress
            watched: cell.model.finished
            onClicked: grid.app.play(cell.model.path)
        }
    }

    footer: Item { width: grid.width; height: 32 }
}

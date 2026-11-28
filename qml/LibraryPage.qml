import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

// The Library tab: every folder on this computer's own drives with videos in it, by name or
// in another order picked under the title (remembered). Each says how many videos it has,
// how long they run altogether, and where it is.
// Opening one shows its videos (FolderPage). Every video in one list is the Videos tab.
Item {
    id: page

    readonly property var app: ApplicationWindow.window
    readonly property var folders: VideoLibrary.folders
    readonly property int videoCount: VideoLibrary.count >= 0 ? VideoLibrary.videoCountIn("") : 0

    clip: true
    // The thumbnails on show are made first. (The order last picked is put back by Main,
    // as its settings are read.)
    StackView.onActivated: VideoLibrary.prioritize("")

    ColumnLayout {
        anchors.fill: parent
        spacing: 0

        PageBar {
            Layout.fillWidth: true
            scrolled: !grid.atYBeginning

            RowLayout {
                Layout.fillWidth: true
                Layout.leftMargin: Theme.pagePadding
                Layout.rightMargin: Theme.pagePadding - 8
                Layout.topMargin: 14
                spacing: 8

                ColumnLayout {
                    Layout.fillWidth: true
                    spacing: 0

                    PageTitle {
                        title: qsTr("Library")
                        subtitle: [page.folders.count === 1 ? qsTr("1 folder") : qsTr("%1 folders").arg(page.folders.count),
                                   page.videoCount === 1 ? qsTr("1 video") : qsTr("%1 videos").arg(page.videoCount)]
                                  .join("  •  ")
                    }
                    WorkProgress {
                        Layout.fillWidth: true
                        Layout.topMargin: 6
                        folder: ""
                    }
                    // Everything in the library, folder by folder.
                    Row {
                        Layout.topMargin: 6
                        Layout.leftMargin: -12   // the icons line up with the title
                        visible: page.videoCount > 0
                        spacing: 4

                        TextAction {
                            text: qsTr("Play all")
                            iconName: "play"
                            onClicked: page.app.playFolder("", false)
                        }
                        TextAction {
                            text: qsTr("Shuffle")
                            iconName: "shuffle"
                            onClicked: page.app.playFolder("", true)
                        }
                    }
                }

                AppActions {}
            }

            // The order, as the Videos tab's sort, with the folders' own: most videos and
            // longest running time.
            DropButton {
                Layout.leftMargin: Theme.pagePadding
                Layout.topMargin: 16
                visible: page.folders.count > 0
                iconName: "sort"
                current: page.folders.sort
                options: [
                    { value: "name", label: qsTr("Name") },
                    { value: "added", label: qsTr("Recently added") },
                    { value: "watched", label: qsTr("Recently watched") },
                    { value: "count", label: qsTr("Most videos") },
                    { value: "duration", label: qsTr("Longest total runtime") },
                    { value: "size", label: qsTr("Largest first") },
                ]
                onChosen: value => {
                    page.folders.sort = value;
                    page.app.librarySort = value;
                }
            }
        }

        // The folders four to a row, as VideoGrid's cards (fewer in a narrow window). A
        // GridView only makes the cards on screen.
        GridView {
            id: grid

            readonly property real gap: 16
            readonly property real gridWidth: width - 2 * Theme.pagePadding + gap
            readonly property int columns: Math.max(1, Math.min(4, Math.floor(gridWidth / (260 + gap))))
            readonly property real cardWidth: Math.floor(gridWidth / columns) - gap

            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            reuseItems: true
            cellWidth: Math.floor(gridWidth / columns)
            // The cover (with its stack), then three lines: name, videos and running time, path.
            cellHeight: Math.round(cardWidth * 9 / 16) + 8 + 70 + 32
            boundsBehavior: Flickable.StopAtBounds

            // The scroller says what the folders are in order of there: the first letter, the
            // month, the running time…
            DateScroller {
                parent: grid
                flickable: grid
                x: grid.width - width - 2
                y: 4
                height: grid.height - 8
                labelAt: y => {
                    for (let dy = 4; dy < 400; dy += 40) {
                        const cell = grid.itemAt(Theme.pagePadding + 10, y + dy);
                        if (cell && cell.model !== undefined)
                            return cell.model.scrollLabel || "";
                    }
                    return "";
                }
            }
            model: page.folders

            SmoothWheel { flickable: grid }

            // A change in the library leaves the folders on screen where they are.
            KeepPlace {
                view: grid
                model: page.folders
                picks: page.folders.sort
                shownBy: (cell, index) => [{ key: cell.children[0].folder, at: index }]
                indexNow: folder => page.folders.indexOf(folder)
            }

            header: ColumnLayout {
                width: grid.width
                spacing: 0

                Item { implicitHeight: 12 }

                EmptyNote {
                    visible: page.folders.count === 0 && !VideoLibrary.scanning
                    Layout.bottomMargin: 12
                    iconName: "folder"
                    text: qsTr("No videos found on this computer.")
                    actionText: qsTr("Rescan")
                    onActionTriggered: page.app.rescanLibrary()
                }
            }

            delegate: Item {
                id: cell
                required property var model
                width: grid.cellWidth
                height: grid.cellHeight

                FolderCard {
                    x: Theme.pagePadding
                    width: grid.cardWidth
                    name: cell.model.name
                    countText: [cell.model.countText, cell.model.durationText].filter(part => part).join("  •  ")
                    extraText: cell.model.location
                    folder: cell.model.folder
                    thumbnail: cell.model.thumbnail
                    loading: cell.model.thumbnailPending
                    onClicked: page.app.openFolder(cell.model.folder)
                }
            }

            footer: Item { width: grid.width; height: 32 }
        }
    }
}

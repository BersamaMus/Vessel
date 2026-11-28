import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

// The Videos tab, where Vessel opens: every video on this computer's own drives in one
// grid, newest first. Each card says when the file was made, how much of it is left to
// watch, and where it is. The pills put the videos under headings (the month each was
// made in, or the folder each is in), and the sort and filters are the same as a
// folder's. The sort and the headings are remembered.
//
// A GridView can't put headings between its cards, so the cards are laid out in rows
// (VideoRows) in a ListView, which can; it still only makes the rows on screen, so
// thousands of videos stay quick.
Item {
    id: page

    readonly property var app: ApplicationWindow.window
    readonly property int videoCount: VideoLibrary.count >= 0 ? VideoLibrary.videoCountIn("") : 0
    // Four big cards to a row, as on YouTube's home page: the thumbnails grow with the
    // window rather than more columns being added. A narrow window has fewer, so no card
    // gets smaller than 260 pixels.
    readonly property real gap: 16
    readonly property real rowGap: 32
    readonly property real gridWidth: list.width - 2 * Theme.pagePadding + gap
    readonly property int columns: Math.max(1, Math.min(4, Math.floor(gridWidth / (260 + gap))))
    readonly property real cellWidth: Math.floor(gridWidth / columns)
    readonly property real cardWidth: cellWidth - gap
    // The thumbnail, then three lines: the title, the date and time left, the path.
    readonly property real cardHeight: Math.round(cardWidth * 9 / 16) + 70
    // What was on screen, while the rows are being made again; and the sort, headings and
    // filters the rows were last made with.
    property var kept: null
    property string picked: ""

    // What's listed, in the order shown.
    function playAll(shuffle) {
        app.playAll(results.paths(), qsTr("Videos"), shuffle);
    }

    // The last part of a folder's path: "Trips" for "C:\Users\me\Videos\Trips".
    function folderName(path) {
        const parts = path.split(/[\\/]/).filter(part => part !== "");
        return parts.length > 0 ? parts[parts.length - 1] : path;
    }

    // The first video (its row in the results) in the rows at `y` down the list, or a
    // little further down, past a heading; -1 if there's none.
    function videoAt(y) {
        for (let dy = 4; dy < 400; dy += 40) {
            const row = list.itemAt(page.width / 2, y + dy);
            if (row && row.first !== undefined)
                return row.first;
        }
        return -1;
    }

    // What the scroller says at `y`: the label of the videos there.
    function labelAt(y) {
        const video = videoAt(y);
        return video >= 0 ? results.get(video).scrollLabel || "" : "";
    }

    function picks() {
        return [results.sort, results.group, results.length, results.progress, results.type, results.resolution].join("|");
    }

    // The rows are made again from scratch when the videos change (one added or deleted) or
    // the window takes more or fewer columns, which would put the list back at the top. So
    // the videos on screen are noted first, to scroll back to. Picking a sort, headings or a
    // filter is different: the new list is meant to start at the top.
    function remember() {
        if (kept || list.atYBeginning || picks() !== picked)
            return;
        const shown = [];
        for (const row of list.contentItem.children) {
            // (Rows set aside for reuse are hidden; with another page on top, all of them are.)
            if (row.first === undefined || (list.visible && !row.visible)
                    || row.y + row.height <= list.contentY || row.y >= list.contentY + list.height)
                continue;
            for (const card of row.children) {
                if (card.path)
                    shown.push({ path: card.path, at: row.first + card.index, offset: list.contentY - row.y });
            }
        }
        kept = shown.sort((a, b) => a.at - b.at);
        Qt.callLater(page.putBack);
    }

    // Scrolls back to where one of those videos was on screen: the one that has moved least
    // in the order, as one just watched may have gone to the front of "Recently watched".
    function putBack() {
        const shown = kept || [];
        kept = null;
        const paths = results.paths();
        let best = null;
        for (const video of shown) {
            const now = paths.indexOf(video.path);
            if (now >= 0 && (!best || Math.abs(now - video.at) < best.moved))
                best = { now: now, moved: Math.abs(now - video.at), offset: video.offset };
        }
        if (!best)
            return;
        list.forceLayout();
        const index = videoRows.rowOf(best.now);
        list.positionViewAtIndex(index, ListView.Beginning);
        const row = list.itemAtIndex(index);
        if (row)
            list.contentY = row.y + best.offset;
        list.returnToBounds();
    }

    Component.onCompleted: picked = picks()

    Connections {
        target: videoRows
        function onModelAboutToBeReset() {
            page.remember();
        }
    }

    clip: true
    // The newest videos get their thumbnails first, as they're at the top.
    StackView.onActivated: VideoLibrary.prioritizeNewest()

    VideoQuery {
        id: results
        sort: page.app ? page.app.videosSort : "added"
        group: page.app ? page.app.videosGroup : ""
        // Picking a sort or headings sets them here (which ends the bindings above). They're
        // kept for next time where they're picked, not whenever they change: as the page
        // opens one is put back before the other, and saving then would lose the other.
        // What the rows are made with is noted once they've been made (see remember()).
        onQueryChanged: Qt.callLater(() => page.picked = page.picks())
    }

    ColumnLayout {
        anchors.fill: parent
        spacing: 0

        PageBar {
            Layout.fillWidth: true
            scrolled: !list.atYBeginning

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
                        title: qsTr("Videos")
                        subtitle: results.filtered
                                  ? qsTr("%1 of %2 videos").arg(results.count).arg(page.videoCount)
                                  : page.videoCount === 1 ? qsTr("1 video") : qsTr("%1 videos").arg(page.videoCount)
                    }
                    WorkProgress {
                        Layout.fillWidth: true
                        Layout.topMargin: 6
                        folder: ""
                    }
                    Row {
                        Layout.topMargin: 6
                        Layout.leftMargin: -12   // the icons line up with the title
                        visible: results.count > 0
                        spacing: 4

                        TextAction {
                            text: qsTr("Play all")
                            iconName: "play"
                            onClicked: page.playAll(false)
                        }
                        TextAction {
                            text: qsTr("Shuffle")
                            iconName: "shuffle"
                            onClicked: page.playAll(true)
                        }
                    }
                }

                AppActions {}
            }

            ViewTabs {
                Layout.leftMargin: Theme.pagePadding
                Layout.topMargin: 16
                visible: page.videoCount > 0
                options: [
                    { value: "", label: qsTr("All") },
                    { value: "date", label: qsTr("By date") },
                    { value: "folder", label: qsTr("By folder") },
                ]
                current: results.group
                onChosen: value => {
                    results.group = value;
                    page.app.videosGroup = value;
                }
            }

            FilterBar {
                Layout.fillWidth: true
                Layout.leftMargin: Theme.pagePadding
                Layout.rightMargin: Theme.pagePadding
                Layout.topMargin: 12
                visible: results.types.length > 0
                query: results
                onSortChosen: value => page.app.videosSort = value
            }
        }

        ListView {
            id: list
            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            // Rows scrolled off are handed the next ones' videos instead of being made again.
            reuseItems: true
            boundsBehavior: Flickable.StopAtBounds

            SmoothWheel { flickable: list }

            model: VideoRows {
                id: videoRows
                query: results
                columns: page.columns
            }

            section.property: results.group !== "" ? "section" : ""
            section.delegate: Item {
                id: heading
                required property string section
                readonly property bool byFolder: results.group === "folder"

                width: list.width
                height: headingColumn.implicitHeight + 32

                Column {
                    id: headingColumn
                    x: Theme.pagePadding
                    y: 20
                    width: parent.width - 2 * Theme.pagePadding
                    spacing: 2

                    Text {
                        width: parent.width
                        text: heading.byFolder ? page.folderName(heading.section) : heading.section
                        color: Theme.textPrimary
                        font.pixelSize: Theme.sectionSize
                        font.weight: Font.Bold
                        elide: Text.ElideRight
                    }
                    // The whole path, as two folders can have the same name.
                    Text {
                        visible: heading.byFolder
                        width: parent.width
                        text: heading.section
                        color: Theme.textSecondary
                        font.pixelSize: 13
                        elide: Text.ElideMiddle
                    }
                }
            }

            header: ColumnLayout {
                width: list.width
                spacing: 0

                Item { implicitHeight: 12 }

                EmptyNote {
                    visible: page.videoCount === 0 && !VideoLibrary.scanning
                    Layout.bottomMargin: 12
                    iconName: "movie"
                    text: qsTr("No videos found on this computer.")
                    actionText: qsTr("Rescan")
                    onActionTriggered: page.app.rescanLibrary()
                }

                EmptyNote {
                    visible: page.videoCount > 0 && results.count === 0 && results.filtered
                    Layout.bottomMargin: 12
                    iconName: "search"
                    text: qsTr("No videos match these filters.")
                }
            }

            delegate: Item {
                id: row
                required property int first
                required property int count
                required property int revision

                width: list.width
                height: page.cardHeight + page.rowGap

                Repeater {
                    model: row.count

                    delegate: VideoCard {
                        id: card
                        required property int index
                        // Read again when the row's videos change (a thumbnail is made).
                        readonly property var video: {
                            row.revision;
                            return results.get(row.first + index);
                        }

                        x: Theme.pagePadding + index * page.cellWidth
                        width: page.cardWidth
                        path: video.path || ""
                        title: video.title || ""
                        subtitle: [video.dateText, video.timeLeft].filter(part => part).join("  •  ")
                        extraText: video.filePath || ""
                        thumbnail: video.thumbnail || ""
                        loading: video.thumbnailPending || false
                        durationText: video.durationText || ""
                        progress: video.progress || 0
                        watched: video.finished || false
                        onClicked: page.app.play(card.path)
                    }
                }
            }

            footer: Item { width: list.width; height: 32 }
        }
    }

    DateScroller {
        flickable: list
        labelAt: y => page.labelAt(y)
        x: list.x + list.width - width - 2
        y: list.y + 4
        height: list.height - 8
    }
}

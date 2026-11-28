import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

// The History tab: everything watched (finished or not) that's here now, newest first,
// under the day it was watched, as a list of rows rather than a grid of cards. Each can
// be taken out of the history; all of it can be cleared.
//
// In a wide window, a panel at the right-hand side (as on YouTube's history page) has a
// summary of Your stats and Clear history, and the list fills the width up to it, lined
// up with the other pages. In a narrower window the panel goes, and those two are
// buttons in the bar at the top instead.
Item {
    id: page

    readonly property var app: ApplicationWindow.window
    readonly property var history: VideoLibrary.history
    readonly property bool wide: width >= 1100
    // The list and the panel take the whole width, inside the page's usual padding.
    readonly property real panelWidth: 320
    readonly property real panelGap: 32
    readonly property real groupWidth: width - 2 * Theme.pagePadding
    readonly property real side: Theme.pagePadding
    readonly property var stats: VideoLibrary.statsRevision >= 0 && VideoLibrary.count >= 0 ? VideoLibrary.watchStats() : ({})

    // "2 h 5 min", "12 min", "Under a minute", as on the stats page.
    function span(seconds) {
        const minutes = Math.floor(seconds / 60);
        if (minutes < 1)
            return seconds > 0 ? qsTr("Under a minute") : qsTr("0 min");
        const hours = Math.floor(minutes / 60);
        if (hours === 0)
            return qsTr("%1 min").arg(minutes);
        return minutes % 60 === 0 ? qsTr("%1 h").arg(hours) : qsTr("%1 h %2 min").arg(hours).arg(minutes % 60);
    }

    clip: true

    // One number in the panel: "Today" over "1 h 20 min".
    component Tile: Rectangle {
        id: tile
        property string label
        property string value

        Layout.fillWidth: true
        implicitHeight: tileColumn.implicitHeight + 24
        radius: Theme.radiusArt
        color: Theme.surfaceHigh

        Column {
            id: tileColumn
            anchors.left: parent.left
            anchors.right: parent.right
            anchors.verticalCenter: parent.verticalCenter
            anchors.leftMargin: 14
            anchors.rightMargin: 14
            spacing: 2

            Text {
                width: parent.width
                text: tile.label
                color: Theme.textSecondary
                font.pixelSize: 12
                elide: Text.ElideRight
            }
            Text {
                width: parent.width
                text: tile.value
                color: Theme.textPrimary
                font.pixelSize: 17
                font.weight: Font.Bold
                elide: Text.ElideRight
            }
        }
    }

    ColumnLayout {
        anchors.fill: parent
        spacing: 0

        PageBar {
            id: bar
            Layout.fillWidth: true
            scrolled: !list.atYBeginning

            RowLayout {
                Layout.fillWidth: true
                Layout.leftMargin: page.StackView.index > 0 ? 8 : page.side
                Layout.rightMargin: page.side - 8
                Layout.topMargin: 14
                spacing: 8

                // Only when it was opened on top of another page.
                IconButton {
                    visible: page.StackView.index > 0
                    Layout.alignment: Qt.AlignTop
                    iconName: "back"
                    tip: qsTr("Back (Esc)")
                    onClicked: page.StackView.view.pop()
                }

                PageTitle {
                    Layout.fillWidth: true
                    title: qsTr("History")
                    subtitle: page.history.count === 1 ? qsTr("1 video") : qsTr("%1 videos").arg(page.history.count)
                }

                // In the panel instead, when there's room for it.
                TextAction {
                    visible: !page.wide
                    Layout.alignment: Qt.AlignTop
                    text: qsTr("Your stats")
                    iconName: "bar_chart"
                    onClicked: page.app.openStats()
                }

                TextAction {
                    Layout.alignment: Qt.AlignTop
                    visible: !page.wide && page.history.count > 0
                    text: qsTr("Clear history")
                    onClicked: clearDialog.open()
                }

                AppActions {}
            }
        }

        EmptyNote {
            visible: page.history.count === 0
            Layout.topMargin: 24
            Layout.leftMargin: page.side
            Layout.rightMargin: page.wide ? page.side + page.panelWidth + page.panelGap : page.side
            iconName: "history"
            text: qsTr("Videos you watch show up here.")
        }

        // Fills the height when there's nothing to list, so the note stays at the top.
        Item {
            visible: page.history.count === 0
            Layout.fillHeight: true
        }

        ListView {
            id: list
            SmoothWheel { flickable: list }

            Layout.fillWidth: true
            Layout.fillHeight: true
            visible: page.history.count > 0
            model: page.history
            boundsBehavior: Flickable.StopAtBounds
            // The rows line up with the title; beside the panel, they stop short of it.
            leftMargin: page.side - 8
            rightMargin: page.wide ? page.side + page.panelWidth + page.panelGap - 8 : page.side - 8
            // A list only places its rows by the margin it starts with: as the window is
            // resized (or maximized), they're moved to the new one.
            onLeftMarginChanged: contentX = -leftMargin
            bottomMargin: 24
            reuseItems: true
            ScrollBar.vertical: ScrollBar {}

            section.property: "detail"
            section.delegate: Text {
                required property string section
                width: list.width
                leftPadding: 8
                topPadding: 20
                bottomPadding: 8
                text: section
                color: Theme.textPrimary
                font.pixelSize: Theme.sectionSize
                font.weight: Font.Bold
            }

            delegate: PickRow {
                id: row
                required property var model
                // On their own, the rows stop at 900 so the remove button stays near the title.
                width: page.wide ? list.width - list.leftMargin - list.rightMargin
                                 : Math.min(list.width - list.leftMargin - list.rightMargin, 900)
                // Bigger pictures when there's room, as on YouTube's history.
                thumbWidth: width >= 800 ? 240 : 160
                titleLines: 2
                path: model.path
                title: model.title
                subtitle: [model.subtitle, model.finished ? qsTr("Watched") : model.remainingText]
                          .filter(part => part).join("  •  ")
                thumbnail: model.thumbnail
                loading: model.thumbnailPending
                durationText: model.durationText
                progress: model.progress
                watched: model.finished
                onClicked: page.app.play(model.path)

                IconButton {
                    anchors.right: parent.right
                    anchors.rightMargin: 8
                    anchors.verticalCenter: parent.verticalCenter
                    visible: row.hovered || hovered
                    iconName: "close"
                    iconColor: Theme.textSecondary
                    tip: qsTr("Remove from history")
                    onClicked: page.app.removeFromHistory(row.model.path)
                }
            }
        }
    }

    // --- The panel, beside the list: Your stats, and Clear history ----------------------
    // Placed by hand over the list's right-hand margin, so the list (and the mouse wheel)
    // still spans the page.
    Rectangle {
        visible: page.wide
        x: page.side + page.groupWidth - width
        y: bar.height + 20
        width: page.panelWidth
        height: panel.implicitHeight + 40
        radius: Theme.radiusCard
        color: Theme.surface

        ColumnLayout {
            id: panel
            anchors.left: parent.left
            anchors.right: parent.right
            anchors.top: parent.top
            anchors.margins: 20
            spacing: 12

            RowLayout {
                Layout.fillWidth: true
                spacing: 4

                Text {
                    Layout.fillWidth: true
                    text: qsTr("Your stats")
                    color: Theme.textPrimary
                    font.pixelSize: Theme.subsectionSize
                    font.weight: Font.Bold
                }
                TextAction {
                    text: qsTr("See all")
                    onClicked: page.app.openStats()
                }
            }

            Text {
                visible: (page.stats.total ?? 0) <= 0
                Layout.fillWidth: true
                text: qsTr("How long you watch shows up here as you go.")
                color: Theme.textSecondary
                font.pixelSize: 13
                wrapMode: Text.Wrap
            }

            GridLayout {
                visible: (page.stats.total ?? 0) > 0
                Layout.fillWidth: true
                columns: 2
                rowSpacing: 8
                columnSpacing: 8

                Tile {
                    label: qsTr("Today")
                    value: page.span(page.stats.today ?? 0)
                }
                Tile {
                    label: qsTr("Last 7 days")
                    value: page.span(page.stats.week ?? 0)
                }
                Tile {
                    label: qsTr("Streak")
                    value: (page.stats.streak ?? 0) === 1 ? qsTr("1 day") : qsTr("%1 days").arg(page.stats.streak ?? 0)
                }
                Tile {
                    label: qsTr("Finished")
                    value: (page.stats.finished ?? 0) === 1 ? qsTr("1 video") : qsTr("%1 videos").arg(page.stats.finished ?? 0)
                }
            }

            Rectangle {
                visible: page.history.count > 0
                Layout.fillWidth: true
                Layout.topMargin: 4
                implicitHeight: 1
                color: Theme.borderSoft
            }

            ColumnLayout {
                visible: page.history.count > 0
                Layout.fillWidth: true
                spacing: 2

                TextAction {
                    Layout.leftMargin: -12   // the icon lines up with the text above
                    text: qsTr("Clear history")
                    iconName: "close"
                    onClicked: clearDialog.open()
                }
                Text {
                    Layout.fillWidth: true
                    text: qsTr("Forgets how far you got in every video. Your videos and your stats stay.")
                    color: Theme.textSecondary
                    font.pixelSize: 13
                    wrapMode: Text.Wrap
                }
            }
        }
    }

    AppDialog {
        id: clearDialog
        title: qsTr("Clear history?")
        text: qsTr("Every video's progress is forgotten. Your videos stay where they are, and so do your stats.")
        confirmText: qsTr("Clear")
        onConfirmed: {
            VideoLibrary.clearHistory();
            page.app.toast(qsTr("History cleared"), { icon: "history" });
        }
    }
}

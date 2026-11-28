import QtQuick
import QtQuick.Controls.Basic

// A folder (or playlist) shown as a small stack of thumbnails, with its name and size.
AbstractButton {
    id: card

    // The folder's path: right-clicking opens its menu (see Main.showFolderMenu). Without
    // one (a playlist), right-clicking asks for a menu with menuRequested().
    property string folder
    property string name
    property string countText
    // A third line, quieter, cut short in the middle: where the folder is.
    property string extraText
    property url thumbnail
    // The cover is still being made.
    property bool loading: false
    // Shown in the corner, and in place of a missing cover.
    property string iconName: "folder"

    signal menuRequested()

    hoverEnabled: true
    focusPolicy: Qt.NoFocus
    padding: 0
    implicitWidth: 240
    implicitHeight: contentItem.implicitHeight

    HoverHandler { cursorShape: Qt.PointingHandCursor }
    TapHandler {
        acceptedButtons: Qt.RightButton
        onTapped: {
            if (card.folder !== "")
                card.ApplicationWindow.window.showFolderMenu(card.folder);
            else
                card.menuRequested();
        }
    }

    background: null

    contentItem: Column {
        spacing: 0

        Item {
            width: card.width
            height: Math.round(width * 9 / 16) + 8

            // The "stack" behind the cover.
            Rectangle {
                anchors.horizontalCenter: parent.horizontalCenter
                y: 0
                width: parent.width - 28
                height: 20
                radius: Theme.radiusArt
                color: Theme.control
            }
            Rectangle {
                anchors.horizontalCenter: parent.horizontalCenter
                y: 4
                width: parent.width - 14
                height: 20
                radius: Theme.radiusArt
                color: Theme.controlHover
            }

            Item {
                id: cover
                y: 8
                width: parent.width
                height: parent.height - 8
                scale: card.hovered ? 1.02 : 1
                Behavior on scale { NumberAnimation { duration: 150; easing.type: Easing.OutCubic } }

                RoundedImage {
                    anchors.fill: parent
                    source: card.thumbnail
                    loading: card.loading
                    placeholderIcon: card.iconName
                }

                Rectangle {
                    anchors.left: parent.left
                    anchors.bottom: parent.bottom
                    anchors.margins: 8
                    width: 30
                    height: 30
                    radius: 8
                    color: Theme.badge
                    Icon {
                        anchors.centerIn: parent
                        name: card.iconName
                        size: 18
                        color: Theme.accent
                    }
                }
            }
        }

        Item { width: 1; height: 10 }

        Text {
            width: card.width
            text: card.name
            color: Theme.textPrimary
            font.pixelSize: 15
            font.weight: Font.DemiBold
            elide: Text.ElideRight
        }

        Text {
            width: card.width
            topPadding: 2
            text: card.countText
            color: Theme.textSecondary
            font.pixelSize: 13
            elide: Text.ElideRight
        }

        Text {
            visible: card.extraText !== ""
            width: card.width
            topPadding: 2
            text: card.extraText
            color: Theme.textTertiary
            font.pixelSize: 12
            elide: Text.ElideMiddle
        }
    }
}

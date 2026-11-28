import QtQuick

// A scroll bar down a list's right-hand side that says where you are as you go, as in Glide:
// the month of the videos it's at, while the list is sorted by date ("October 2026"). It's
// said while the list is scrolled any way (the wheel too), and for a moment after.
//
// A slim bar that widens under the mouse, to be dragged, or clicked anywhere along to jump
// there; the wheel over it still scrolls the list. It stands in for the list's own scroll
// bar. Put it over the list's right-hand edge:
//
//     DateScroller { flickable: list; labelAt: y => …; anchors { top: list.top; bottom: list.bottom; right: list.right } }
Item {
    id: scroller

    required property Flickable flickable
    // What's said of the videos at the top of the list, scrolled to `contentY`; "" for nothing.
    property var labelAt: y => ""

    // How far the list can scroll, and how far down it is (0 to 1).
    readonly property real extent: flickable.contentHeight + flickable.topMargin + flickable.bottomMargin - flickable.height
    readonly property real fraction: extent > 0 ? Math.max(0, Math.min(1, (flickable.contentY - flickable.originY + flickable.topMargin) / extent)) : 0
    readonly property real thumbHeight: 48
    readonly property real thumbY: fraction * Math.max(0, height - thumbHeight)
    readonly property bool hovered: mouse.containsMouse
    readonly property bool dragging: mouse.pressed
    // Just scrolled: the label is shown until the list has been still a moment.
    property bool scrolled: false
    readonly property bool speaking: (scrolled || dragging) && now !== ""
    // What there is to say where the list is now; "" for videos with nothing to go by (of
    // unknown length, say).
    property string now: ""
    // What was said last: faded out rather than gone at once.
    property string said: ""
    // Where along the thumb it's held, from its top.
    property real heldAt: 0

    function update() {
        now = labelAt(flickable.contentY);
        said = now || said;
    }

    // Dragged (or clicked) to `y` along the bar: the list is scrolled as far down as that.
    function moveTo(y) {
        const travel = height - thumbHeight;
        const along = travel <= 0 ? 0 : Math.max(0, Math.min(1, (y - heldAt) / travel));
        flickable.contentY = flickable.originY - flickable.topMargin + along * extent;
    }

    width: 16
    visible: extent > 0 && height > thumbHeight
    z: 2

    Connections {
        target: scroller.flickable
        function onContentYChanged() {
            scroller.scrolled = true;
            quiet.restart();
            scroller.update();
        }
    }

    Timer {
        id: quiet
        interval: 1200
        onTriggered: scroller.scrolled = false
    }

    // The track, under the mouse.
    Rectangle {
        anchors.fill: parent
        radius: 8
        color: Theme.hover
        visible: scroller.hovered || scroller.dragging
    }

    Rectangle {
        anchors.right: parent.right
        anchors.rightMargin: 3
        y: scroller.thumbY
        width: scroller.hovered || scroller.dragging ? 10 : 6
        height: scroller.thumbHeight
        radius: 5
        color: scroller.dragging ? Theme.accent : scroller.hovered ? Theme.textSecondary : Theme.textTertiary
        Behavior on width { NumberAnimation { duration: 120 } }
    }

    // Pressed on the thumb, it's held where it was taken; elsewhere, its middle jumps there.
    // The wheel isn't taken, so it reaches the list beneath.
    MouseArea {
        id: mouse
        anchors.fill: parent
        hoverEnabled: true
        preventStealing: true
        cursorShape: Qt.PointingHandCursor
        onPressed: event => {
            const onThumb = event.y >= scroller.thumbY && event.y <= scroller.thumbY + scroller.thumbHeight;
            scroller.heldAt = onThumb ? event.y - scroller.thumbY : scroller.thumbHeight / 2;
            scroller.moveTo(event.y);
            scroller.update();
        }
        onPositionChanged: event => {
            if (pressed)
                scroller.moveTo(event.y);
        }
    }

    // The label beside the thumb.
    Rectangle {
        x: -width - 8
        y: scroller.thumbY + (scroller.thumbHeight - height) / 2
        width: label.implicitWidth + 32
        height: label.implicitHeight + 16
        radius: Theme.radiusArt
        color: Theme.surfaceHigh
        border.color: Theme.border
        opacity: scroller.speaking ? 1 : 0
        visible: opacity > 0
        Behavior on opacity { NumberAnimation { duration: 200 } }

        Text {
            id: label
            anchors.centerIn: parent
            text: scroller.said
            color: Theme.textPrimary
            font.pixelSize: 14
            font.weight: Font.Bold
        }
    }
}

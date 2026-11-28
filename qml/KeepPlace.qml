import QtQuick

// Keeps a list where it is when its rows are made again from scratch (a video added or
// deleted, say), which would otherwise put it back at the top: what's on screen is noted
// first, and scrolled back to afterwards. Picking a sort or a filter is different: the new
// list is meant to start at the top.
//
//     KeepPlace { view: grid; model: grid.model; shownBy: …; indexNow: … }
Item {
    id: keep

    // The ListView or GridView, and the model whose resets are watched.
    required property Flickable view
    property var model
    // The sort and filters the list is made with, as one string: a change of them starts at the top.
    property string picks
    // What the delegate at `index` shows: [{ key, at }], a key that finds the same thing
    // again (a path) and where it is in the model.
    property var shownBy: (item, index) => []
    // Where that thing is in the model now; -1 if it's gone.
    property var indexNow: key => -1
    // The view's delegate for a place in the model (the Videos tab has several to a delegate).
    property var delegateFor: at => at

    // What was on screen, while the list is being made again; and the picks it was last made with.
    property var kept: null
    property string picked

    visible: false
    Component.onCompleted: picked = picks
    // Noted once the list has been made with them, not as they change.
    onPicksChanged: Qt.callLater(() => keep.picked = keep.picks)

    function remember() {
        if (kept || view.atYBeginning || picks !== picked)
            return;
        const top = view.contentY;
        const shown = [];
        // Looking at what's above the cards (a drive's folders, say), the distance from the
        // top is what to keep, so no card is noted.
        const header = view.headerItem;
        if (!header || top >= header.y + header.height) {
            // Felt for across the view rather than taken from its children, which include
            // delegates set aside for reuse.
            const seen = new Set();
            for (let y = 1; y < view.height; y += 20) {
                for (let x = 40; x < view.width; x += 100) {
                    const index = view.indexAt(x, top + y);
                    const item = index >= 0 && !seen.has(index) ? view.itemAtIndex(index) : null;
                    if (!item)
                        continue;
                    seen.add(index);
                    for (const thing of shownBy(item, index))
                        shown.push({ key: thing.key, at: thing.at, offset: top - item.y });
                }
            }
        }
        kept = { fromTop: top - view.originY, shown: shown.sort((a, b) => a.at - b.at) };
        Qt.callLater(keep.putBack);
    }

    // Scrolls back to where one of those things was on screen: the one that has moved least
    // in the order, as one just watched may have gone to the front of "Recently watched".
    function putBack() {
        const was = kept;
        kept = null;
        if (!was)
            return;
        view.forceLayout();
        let best = null;
        for (const thing of was.shown) {
            const now = indexNow(thing.key);
            if (now >= 0 && (!best || Math.abs(now - thing.at) < best.moved))
                best = { now: now, moved: Math.abs(now - thing.at), offset: thing.offset };
        }
        if (best) {
            const index = delegateFor(best.now);
            view.positionViewAtIndex(index, ListView.Beginning);
            const item = view.itemAtIndex(index);
            if (item)
                view.contentY = item.y + best.offset;
        } else {
            view.contentY = view.originY + was.fromTop;
        }
        view.returnToBounds();
    }

    Connections {
        target: keep.model ?? null
        function onModelAboutToBeReset() {
            keep.remember();
        }
    }
}

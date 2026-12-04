/**
 * The MIT License
 * Copyright © 2020 Stephen Dankbar
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
import QtQuick 2.11
import QtQuick.Controls 6.5
import com.github.sdankbar.jaqumal 0.4

/**
 * A JListView with a filter text field above it. Type to narrow the list.
 *
 * Pair with a JQMLFilterableListViewModel: bind `model` to that model's view model. Filter-text changes are
 * delivered to the Java model automatically (via a ListFilterChangedEvent keyed on the model name), so callers
 * do NOT need to wire an invokable to relay the text. Exposes the same `model`/`delegate`/`listView` handles as
 * a bare JListView. The `filterTextChanged` signal is still emitted for callers that want to react in QML.
 */
Item {
    id: root

    property alias model: list.model
    property alias delegate: list.delegate
    property alias listView: list
    property bool selectionFollowsHighlight: false
    property string placeholderText: "Type to filter..."

    // Geometry of the filter text field, exposed so callers can align sibling controls with it.
    readonly property alias filterField: filterField
    readonly property alias filterHeight: filterField.height

    // Also emitted whenever the filter text changes, for callers that want to react in QML. Setting the filter
    // on the Java model is handled automatically below, so connecting this is optional.
    signal filterTextChanged(string text)

    EventBuilder {
        id: eventing
    }

    function clearFilter() {
        filterField.clear()
    }

    TextField {
        id: filterField
        anchors.left: parent.left
        anchors.right: parent.right
        anchors.top: parent.top
        height: 25
        selectByMouse: true
        placeholderText: root.placeholderText
        // Leave room for the clear button so text does not run under it.
        rightPadding: clearButton.width + 4

        // Keep the field in sync when the model's filter text changes programmatically (e.g. the Java model calls
        // clearFilter()/setFilterText()). The property binding updates the field from the model's published filter
        // text; the guard in onTextChanged prevents the resulting change from looping a redundant event back.
        // The model may be null OR undefined before it is assigned (e.g. imperative assignment after creation), so
        // guard on truthiness and on root being present.
        property string modelFilterText: (list.model && list.model.root) ? list.model.root.filterText : ""
        onModelFilterTextChanged: {
            if (text !== modelFilterText) {
                text = modelFilterText
            }
        }

        onTextChanged: {
            // Deliver the new filter text straight to the paired JQMLFilterableListViewModel, keyed by model
            // name (mirrors how JListView reports selection changes). No app-side invokable required. Skip if the
            // text already matches the model (i.e. this change came from the programmatic sync above) to avoid a loop.
            if (list.model && list.model.root && text !== list.model.root.filterText) {
                eventing.addString(list.model.modelName)
                eventing.addString(text)
                eventing.fireEvent("ListFilterChangedEvent")
            }
            root.filterTextChanged(text)
        }

        Button {
            id: clearButton
            text: "X"
            width: height
            anchors.right: parent.right
            anchors.top: parent.top
            anchors.bottom: parent.bottom
            anchors.margins: 2
            visible: filterField.text.length > 0
            focusPolicy: Qt.NoFocus
            onClicked: root.clearFilter()
        }
    }

    // Bordered frame around the list, matching the look of the plain StandardList this replaces.
    Rectangle {
        id: listBorder
        border.color: "black"
        anchors.left: parent.left
        anchors.right: parent.right
        anchors.top: filterField.bottom
        anchors.topMargin: 2
        anchors.bottom: parent.bottom

        JListView {
            id: list
            clip: true
            anchors.fill: parent
            anchors.margins: 1
            selectionFollowsHighlight: root.selectionFollowsHighlight

            ScrollBar.vertical: ScrollBar {
                policy: ScrollBar.AlwaysOn
            }
        }
    }
}

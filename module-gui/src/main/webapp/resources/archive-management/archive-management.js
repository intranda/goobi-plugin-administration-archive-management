/**
 * Scripts of the archive management plugin. The functions are called from event handlers in the page, so they are
 * attached to window.
 */

/** Click the search button when Enter is pressed in the search field. */
window.submitSearch = function submitSearch(e) {
    e.stopPropagation();
    e.preventDefault();
    if (e.key != 'Enter' || e.target.value === '') {
        return;
    }

    const submit = document.querySelector('#SearchFilter');
    submit.dispatchEvent(new MouseEvent('click', {
        view: window,
        bubbles: true,
        cancelable: true,
    }));
};

/** Show the name of the chosen file next to the upload button, as ajax onevent handler. */
window.displayFileName = function displayFileName(data) {
    const input = document.querySelector('[id$="fileUpload"]');
    if (data.status === 'success' && input.value != "") {
        const fileNameDisplay = document.querySelector('.upload-file-name');
        fileNameDisplay.textContent = input.value.split(/(\\|\/)/g).pop();
    }
};

/** Scroll the clicked element of the tree into view, as ajax onevent handler. */
window.scrollToClickedElement = function scrollToClickedElement(data) {
    if (data.status === 'success') {
        document.getElementById(data.source.id).scrollIntoView({block: 'nearest', inline: 'nearest'});
    }
};

/** Scroll the selected node of the tree into view, as ajax onevent handler. */
window.scrollToCurrentNode = function scrollToCurrentNode(data) {
    if (data.status === 'success') {
        const currentNode = document.querySelector('.current-node');
        if (currentNode) {
            currentNode.scrollIntoView({block: 'nearest', inline: 'center'});
        }
    }
};

// Reusable UI components. Available everywhere as bertilComponents.
// Every public function follows the convention appendX(parent, options): it creates an element, appends it to parent and returns it.
window.bertilComponents = (() => {

    // Creates an element with the tag name (such as "div"), appends it to the parent and returns it; private, the append* functions build on it.
    const createElement = ( tagName, parent ) => {
        const element = document.createElement(tagName);
        parent.appendChild(element);
        return element;
    };

    // Creates an <h1>, appends it to the parent and returns it; options.label is its text.
    const appendHeader1 = ( parent, options = {} ) => {
        const header = createElement("h1", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            header.innerText = options.label;
        }
        return header;
    };

    // Creates an <h2>, appends it to the parent and returns it; options.label is its text.
    const appendHeader2 = ( parent, options = {} ) => {
        const header = createElement("h2", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            header.innerText = options.label;
        }
        return header;
    };

    // Creates a <p>, appends it to the parent and returns it; options.label is its text and options.className its CSS class.
    const appendParagraph = ( parent, options = {} ) => {
        const paragraph = createElement("p", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            paragraph.innerText = options.label;
        }
        if( options.className !== undefined ) {
            paragraph.className = options.className;
        }
        return paragraph;
    };

    // Creates a <span>, appends it to the parent and returns it, for a piece of text inside a line, such as an author's name; options.label is its text and options.className its CSS class.
    const appendSpan = ( parent, options = {} ) => {
        const span = createElement("span", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            span.innerText = options.label;
        }
        if( options.className !== undefined ) {
            span.className = options.className;
        }
        return span;
    };

    // Creates a <code>, appends it to the parent and returns it, for commands and other text meant to be copied as is; options.label is its text.
    const appendCode = ( parent, options = {} ) => {
        const code = createElement("code", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            code.innerText = options.label;
        }
        return code;
    };

    // Creates an <a>, appends it to the parent and returns it; options.label is its text and options.href is where it leads.
    const appendLink = ( parent, options = {} ) => {
        const link = createElement("a", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            link.innerText = options.label;
        }
        if( options.href !== undefined ) {
            link.href = options.href;
        }
        return link;
    };

    // Creates a <div>, appends it to the parent and returns it, as a container to put other elements in; options.className is its CSS class.
    const appendDiv = ( parent, options = {} ) => {
        const div = createElement("div", parent);
        if( options.className !== undefined ) {
            div.className = options.className;
        }
        return div;
    };

    // Removes everything inside the element, so it can be filled again from scratch.
    const clearChildren = ( element ) => {
        element.innerHTML = "";
    };

    // Creates a <table>, appends it to the parent and returns it; there are no options yet.
    const appendTable = ( parent, options = {} ) => {
        return createElement("table", parent);
    };

    // Creates a <tr>, appends it to the parent (a table) and returns it, so header and data cells have a row to go in; there are no options yet.
    const appendTableRow = ( parent, options = {} ) => {
        return createElement("tr", parent);
    };

    // Creates a <td>, appends it to the parent (a row) and returns it; options.label is its text and options.className its CSS class.
    const appendTableCell = ( parent, options = {} ) => {
        const cell = createElement("td", parent);
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            cell.innerText = options.label;
        }
        if( options.className !== undefined ) {
            cell.className = options.className;
        }
        return cell;
    };

    // Creates an <input type="text">, appends it to the parent and returns it, so the caller can read its value later; there are no options yet.
    const appendInputText = ( parent, options = {} ) => {
        const input = createElement("input", parent);
        input.type = "text";
        return input;
    };

    // Creates an <input type="number">, appends it to the parent and returns it; read it with valueAsNumber, which gives NaN when it is empty. There are no options yet.
    const appendInputNumber = ( parent, options = {} ) => {
        const input = createElement("input", parent);
        input.type = "number";
        return input;
    };

    // Creates a <textarea>, appends it to the parent and returns it, for text that spans several lines; there are no options yet.
    const appendTextArea = ( parent, options = {} ) => {
        return createElement("textarea", parent);
    };

    // Creates a <button>, appends it to the parent and returns it; options.label is its text and options.onclick runs when it is clicked.
    const appendButton = ( parent, options = {} ) => {
        const button = createElement("button", parent);
        // Type "button" keeps it from submitting a surrounding form
        button.type = "button";
        // innerText (not innerHTML), so the label is never parsed as HTML
        if( options.label !== undefined ) {
            button.innerText = options.label;
        }
        if( options.onclick ) {
            button.addEventListener("click", options.onclick);
        }
        return button;
    };

    // Only these functions are exposed on window.bertilComponents; createElement stays private to the self-invoking function
    return {
        appendHeader1,
        appendHeader2,
        appendParagraph,
        appendSpan,
        appendCode,
        appendLink,
        appendDiv,
        clearChildren,
        appendTable,
        appendTableRow,
        appendTableCell,
        appendInputText,
        appendInputNumber,
        appendTextArea,
        appendButton
    };

})();

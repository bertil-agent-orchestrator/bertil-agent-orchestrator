// Reads the query parameters of the current page's URL. Available everywhere as bertilQPS.
window.bertilQPS = (() => {

    // The value of the query parameter (such as "5" for "?id=5"), "" when it is in the URL without a value, or undefined when it is not in the URL at all.
    const getQueryParameter = ( key ) => {
        const value = new URLSearchParams(window.location.search).get(key);
        // URLSearchParams gives null for a missing key; undefined matches how the rest of the code checks for missing values
        return value === null ? undefined : value;
    };

    // Only these functions are exposed on window.bertilQPS; everything else stays private to the self-invoking function
    return {
        getQueryParameter
    };

})();

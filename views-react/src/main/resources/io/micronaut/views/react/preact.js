// JSON that is safe inside a script element: a string of the props must not be able to end the element or to
// start a comment in it, so the characters HTML reads there are written as escapes, which JSON reads back as
// the same text. The two line separators are escaped as well, since older browsers end a line of script at them.
function scriptJson(value) {
    return JSON.stringify(value)
        .replace(/</g, '\\u003c')
        .replace(/>/g, '\\u003e')
        .replace(/&/g, '\\u0026')
        .replace(/\u2028/g, '\\u2028')
        .replace(/\u2029/g, '\\u2029');
}

export function ssr(component, props, callback, clientBundleURL) {
    globalThis.Micronaut = {};
    const url = callback.url();
    if (url)
        props = {...props, "url": url};
    const html = renderToString(preact.h(component, props, null))
    callback.write(html)
    // As in react.js: without a client bundle there is nothing to hydrate, so emit markup only.
    if (!clientBundleURL) {
        return;
    }
    const boot = {
        rootProps: props,
        rootComponent: component.name,
    };

    // The Micronaut object defined here is not the same as the Micronaut object defined server side.
    callback.write(`<script type="text/javascript">var Micronaut = ${scriptJson(boot)};</script>`)
    callback.write(`<script type="text/javascript" src="${clientBundleURL}" async="true">`)
}

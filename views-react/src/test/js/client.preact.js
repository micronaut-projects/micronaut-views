import {h, render} from 'preact'

const pageComponentName = Micronaut.rootComponent;

import(`./components/${pageComponentName}.js`).then(module => {
    // a page component is the default export of its module, or is exported by its name
    const PageComponent = module.default ?? module[pageComponentName]
    render(h(PageComponent, Micronaut.rootProps, null), document)
})

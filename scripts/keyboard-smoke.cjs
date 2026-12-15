const {chromium}=require("playwright-core");
(async()=>{
    const b=await chromium.launch({channel:"chrome", headless:true});
    try {
        for (const width of [1280, 390]) {
            const p=await b.newPage({viewport:{width,height:844}});
            p.setDefaultTimeout(8000);
            p.on('pageerror',e=>console.error(e.message));
            const press=k=>p.keyboard.press(k);
            const check=async s=>{await p.waitForSelector(s+':focus');console.log(s)};
            await p.goto(process.env.SUPPORTFIT_TEST_URL || 'http://127.0.0.14:18084/');
            await press('Tab');
            await check('#skip-chat');
            await press('Tab');
            await check('#skip-notices');
            await press('Enter');
            await check('#official-heading');
            await p.waitForSelector('#official-notices article');
            await press('Escape');
            await check('#consent input');
            await press('Space');
            await press('Tab');
            await check('#start');
            await press('Enter');
            await check('#region-confirm button');
            await press('Enter');
            await check('#age-years');
            await p.keyboard.type('2001');
            await press('Enter');
            await check('#official-heading');
            const evidence = p.locator('.personal-assessment button').first();
            await evidence.waitFor();
            for (let i=0;i<100 && !(await evidence.evaluate(e=>e===document.activeElement));i++) await press('Tab');
            await check('.personal-assessment button');
            await press('Enter');
            await check('.matched-evidence');
            await press('Escape');
            await check('#message');
            const controls=await p.locator('input,textarea,select').evaluateAll(ns=>ns.filter(e=>!e.labels?.length&&!e.ariaLabel&&!e.hasAttribute('aria-labelledby')).map(e=>e.outerHTML.slice(0,100)));
            if(controls.length)throw Error(JSON.stringify(controls));

            await press('Shift+Enter');
            if(await p.inputValue('#message')!=='\n')throw Error('newline');
            const reach = async selector => {
                for(let i=0;i<100 && !await p.locator(selector+':focus').count();i++) await press('Tab');
                await check(selector);
            };
            await reach('#skip-chat');
            await press('Enter');
            await check('#message');
            await reach('#open-ansan');
            await press('Enter');
            await check('#ansan-keyword');
            await press('Escape');
            await check('#open-ansan');
            p.on('dialog',d=>d.accept());
            await reach('#erase');
            await press('Enter');
            await check('#consent input');
            await p.close();
        }
    }finally{await b.close()}
})().catch(e=>{console.error(e.message);process.exitCode=1});

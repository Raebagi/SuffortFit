const {chromium}=require('playwright-core');const assert=require('node:assert/strict');(async()=>{let b=await chromium.launch({channel:'chrome'});try{for(const width of [1280,390]){
let p=await b.newPage({viewport:{width,height:844}});p.setDefaultTimeout(8500);p.on('pageerror',e=>console.log('error',e.message));let l=s=>p.locator(s);
const base=process.env.SUPPORTFIT_TEST_URL;if (!base)throw Error('Set SUPPORTFIT_TEST_URL');
assert.equal((await p.goto(base)).status(),200);
assert.equal((await p.request.get(base+'/discovery-review.html')).status(),404);
await l('#consent input').check();await l('#start').click();await l('#region-confirm button[value=ANSAN]').click();await l('#age-years').fill('2001');await l('#age-years').press('Enter');
await l('#closed-notices > summary').waitFor();console.log(width,await l('#closed-notices > summary').innerText());
assert.equal(await l('#closed-notices[open]').count(),0);
assert.equal(await l('#official-notices > :not(#closed-notices) article[data-recruitment-status=CLOSED]').count(),0);
await l('#closed-notices > summary').click();await l('#closed-notices article:visible').first().waitFor();
await l('#gov-benefits summary').click();await l('#gov-results a').first().waitFor();assert.equal(await l('#gov-results a').count(),4);await l('#gov-query').fill('주거급여');console.log(await l('#gov-results a').innerText());
await l('#notice-filters summary').click();await l('#notice-query').fill('청년월세');await l('#closed-notices article:visible').first().waitFor();console.log(await l('#closed-notices article:visible h4').allTextContents());
p.on('dialog',d=>d.accept());await l('#erase').click();await l('#consent').waitFor();await p.close()
}}finally{await b.close()}})()

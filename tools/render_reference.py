# Renders design/reference/*.png from design/Penny_Pulse.html. Needs: pip install playwright pillow; Google Chrome installed.
# Run from the repo root: python tools/render_reference.py

import re,sys,json
from playwright.sync_api import sync_playwright
src='design/Penny_Pulse.html'
s=open(src,encoding='utf8').read()
assert s.count('renderVals() {')==1
s=s.replace('renderVals() {','renderVals() { window.__c = this;')
assert s.count('this.props.homeState && this.props.homeState')==1
s=s.replace('this.props.homeState && this.props.homeState !== \'auto\' ? this.props.homeState','(window.__hs||this.props.homeState) && (window.__hs||this.props.homeState) !== \'auto\' ? (window.__hs||this.props.homeState)')
open('/tmp/penny_harness.html','w',encoding='utf8').write(s)
OUT='design/reference/'
with sync_playwright() as p:
    b=p.chromium.launch(channel='chrome')
    pg=b.new_page(viewport={'width':460,'height':940},device_scale_factor=2)
    pg.goto('file:///tmp/penny_harness.html')
    pg.wait_for_function('window.__c')
    pg.wait_for_timeout(2500)
    def st(patch,name,after=None):
        pg.evaluate('p=>window.__c.setState(p)',patch)
        pg.wait_for_timeout(400)
        pg.screenshot(path=OUT+name+'.png')
        print('shot',name)
    def reset(): pg.evaluate('()=>window.__c.setState({screen:"home",sheet:null,toast:null})')
    st({'screen':'home','sheet':None},'home')
    pg.evaluate('()=>{window.__c.state.add}')
    st({'screen':'add','sheet':None},'add')
    pg.evaluate("()=>window.__c.setAdd({cat:'c-food',expr:'260',details:true,why:'impulse'})");pg.wait_for_timeout(300);pg.screenshot(path=OUT+'add-filled.png')
    pg.evaluate("()=>window.__c.setAdd({mode:'in',cat:null,expr:'',details:false})");pg.wait_for_timeout(300);pg.screenshot(path=OUT+'add-income.png')
    pg.evaluate("()=>window.__c.setAdd({mode:'transfer',cat:null,expr:'5000'})");pg.wait_for_timeout(300);pg.screenshot(path=OUT+'add-transfer.png')
    pg.evaluate("()=>window.__c.setAdd({mode:'out',cat:null,expr:'',from:'a-hdfc',to:'a-cash'})")
    st({'screen':'records','sheet':None},'records')
    st({'screen':'budget','sheet':None},'budget')
    st({'screen':'categories','sheet':None,'tab':'expense'},'categories')
    st({'screen':'categories','tab':'income'},'categories-income'); 
    st({'tab':'expense'},'categories')
    st({'screen':'analysis'},'analysis')
    st({'screen':'accounts'},'accounts')
    st({'screen':'settings'},'settings')
    # onboarding
    allsel=['food','groceries','transport','rent','bills','health','personal','shopping','entertainment','other']
    for i in (1,2,3):
        st({'screen':'onboarding','sheet':None,'ob':{'step':i,'email':'udit@example.com','income':'26250','msd':'28','selected':allsel}},'onboarding-%d'%i)
    st({'screen':'login'},'login')
    # sheets
    st({'screen':'budget','ob':None},'budget')
    pg.evaluate("()=>window.__c.openLimit('c-food')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-limit.png')
    pg.evaluate("()=>window.__c.closeSheet()")
    pg.evaluate("()=>window.__c.openIncome()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-income.png')
    pg.evaluate("()=>window.__c.closeSheet()")
    pg.evaluate("()=>window.__c.setState({screen:'categories'})")
    pg.evaluate("()=>window.__c.openCatForm('c-food')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-category.png')
    pg.evaluate("()=>window.__c.openMerge()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-merge.png')
    pg.evaluate("()=>window.__c.setState({sheet:null,catForm:null,mergeForm:null})")
    pg.evaluate("()=>window.__c.setState({screen:'records'})")
    tid=pg.evaluate("()=>window.__c.state.txns.find(t=>t.period==='p1'&&t.cat==='c-food').id")
    pg.evaluate("id=>window.__c.openTxn(id)()",tid);pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-txn.png')
    pg.evaluate("()=>window.__c.startEdit()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-txn-edit.png')
    pg.evaluate("()=>window.__c.setState({sheet:null,editTxn:null})")
    pg.evaluate("()=>window.__c.setState({screen:'accounts'})")
    pg.evaluate("()=>window.__c.openAcctForm('a-hdfc')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-account.png')
    pg.evaluate("()=>window.__c.setState({sheet:null,acctForm:null,screen:'add'})")
    pg.evaluate("()=>window.__c.openAcct('account')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-acct.png')
    pg.evaluate("()=>window.__c.setState({sheet:'catpick'})");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-catpick.png')
    pg.evaluate("()=>window.__c.setState({sheet:null,screen:'home'})")
    pg.evaluate("()=>window.__c.openSheet('notif')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-notif.png')
    pg.evaluate("()=>window.__c.setState({sheet:null,screen:'settings'})")
    pg.evaluate("()=>window.__c.openSheet('msd')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-msd.png')
    pg.evaluate("()=>window.__c.reqToken()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-del.png')
    pg.evaluate("()=>window.__c.setState({sheet:null,screen:'home'})")
    pg.evaluate("()=>window.__c.openSheet('menu')()");pg.wait_for_timeout(400);pg.screenshot(path=OUT+'sheet-menu.png')
    pg.evaluate("()=>window.__c.setState({sheet:null})")
    # home states
    for hs in ['ready','no_transactions','insufficient_data','no_budget']:
        pg.evaluate("h=>{window.__hs=h;window.__c.setState({screen:'home',sheet:null})}",hs)
        pg.wait_for_timeout(400);pg.screenshot(path=OUT+'home-%s.png'%hs);print(hs)
    b.close()

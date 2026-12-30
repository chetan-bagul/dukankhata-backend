// Run with Node from the React project root. Safe for the Part 23 and Part 24 layouts.
import {readFileSync,writeFileSync,existsSync} from "node:fs";
import {resolve} from "node:path";
const root=resolve(process.argv[2]||".");
const files=[
 ["src/pages/OperationsPage.jsx",[
   ["setEditing(detail.id);setForm({...fresh(),date:detail.expenseDate",
    "setEditing(detail.id);setForm({...fresh(),expectedVersion:detail.version,date:detail.expenseDate"],
   ["    const requestKey=requestId(mode,payload);",
    `    if (editing && mode === "expenses") {
      // Keep the version seen when the form opened, including zero.
      if (form.expectedVersion == null) throw new Error("Reopen the latest expense before saving.");
      payload.expectedVersion = form.expectedVersion;
    }
    const requestKey=requestId(mode,payload);`]
 ]],
 ["src/i18n/operationsMessages.js",[
   ["export const operationsMessages = {",`export const operationsMessages = {
  "Expense changed. Reopen the latest record before saving.":["खर्च बदलला आहे. जतन करण्यापूर्वी नवीन नोंद पुन्हा उघडा.","खर्च बदल गया है। सहेजने से पहले नवीनतम रिकॉर्ड फिर से खोलें।"],
  "Reopen the latest expense before saving.":["जतन करण्यापूर्वी नवीन खर्च पुन्हा उघडा.","सहेजने से पहले नवीनतम खर्च फिर से खोलें।"],`]
 ]]
];
const pending=[];
for (const [name, edits] of files) {
 const path=resolve(root,name);
 const original=readFileSync(path,"utf8");
 let text=original;
 for(const [key,change] of edits) {
  const replacement=original.includes("\r\n")?change.replaceAll("\n","\r\n"):change;
  if(text.includes(replacement))continue;
  if(text.split(key).length!==2) throw Error("Different React layout. No changes written. Check "+name);
  text=text.replace(key,()=>replacement);
 }
 if(text!==original){
  const backup=resolve(root,"before-version-"+name.split("/").pop()+".bak");
  if(existsSync(backup))throw Error("Backup already exists. No changes written: "+backup);
  pending.push({path,backup,original,text});
 }
}
for(const file of pending)writeFileSync(file.backup,file.original,{flag:"wx"});
for(const file of pending)writeFileSync(file.path,file.text);
console.log("Expense version support ready. Files updated:",pending.length);

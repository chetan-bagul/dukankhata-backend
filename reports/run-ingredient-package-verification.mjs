import fs from 'node:fs';
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
import { execFileSync } from 'node:child_process';
import assert from 'node:assert/strict';
import os from 'node:os';
import path from 'node:path';

const reports = process.env.PACKAGE_REPORT_DIR || 'reports';
const prefix = 'Part-11.10.3.8-Postman-';
const auth = '/api/v1/auth/';
const business = '/api/v1/businesses';
const parent = business + '/{{businessId}}/ingredients/{{ingredientId}}';
const list = parent + '/packages';
const detail = list + '/{{testPackageId}}';
const body = (packageName = '{{testPackageName}}', quantityPerPackage = 50) =>
    JSON.stringify({ packageName, quantityPerPackage });
const item = [];
const metadata = new Map();
const test = (title, expression) => 'pm.test(' + JSON.stringify(title) + ', () => {' + expression + '});';
const v = name => "pm.variables.get('" + name + "')";
const set = (name, value) => "pm.variables.set('" + name + "'," + value + ");";
const eq = (actual, expected) => 'pm.expect(' + actual + ').to.eql(' + expected + ');';
const expectFixture = v('fixture') + " === 'yes'";
const expectTemporary = expectFixture + ' && Number(' + v('testPackageId') + ') > 0 && ' +
    v('testPackageId') + ' !== ' + v('existingPackageId');
const packageFields = (quantity, active, name) => test('Package fields',
    eq('data.id', 'Number(' + v('testPackageId') + ')') +
    eq('data.businessId', 'Number(' + v('businessId') + ')') +
    eq('data.ingredientId', 'Number(' + v('ingredientId') + ')') +
    eq('data.packageName', v(name || (quantity === 50 ? 'testPackageName' : 'updatedName'))) +
    eq('Number(data.quantityPerPackage)', quantity) + eq('data.baseUnit', v('baseUnit')) + eq('data.active', active));
const member = (included, active) => test('List membership and filter',
    "pm.expect(data).to.be.an('array');" +
    eq('data.some(p => p.id === Number(' + v('testPackageId') + '))', included) +
    (active === undefined ? '' : eq('data.every(p => p.active === ' + active + ')', true)));

function add(id, title, method, endpoint, status, options = {}) {
    const { raw, owner = 'A', csrf = 'valid', guard = expectTemporary, checks = '', message, field } = options;
    const name = id + ' ' + title;
    const before = [];
    if (guard) before.push('if (!(' + guard + ')) pm.execution.skipRequest();');
    if (owner === 'invalid') before.push("pm.request.headers.upsert({key:'Cookie',value:'DUKAN_SESSION=invalid'});");
    if (owner === 'A' || owner === 'B') {
        before.push("if (" + v('cookie' + owner) + ") pm.request.headers.upsert({key:'Cookie',value:'DUKAN_SESSION='+" + v('cookie' + owner) + "});");
        if (method !== 'GET' && csrf !== 'missing') {
            before.push("if (" + v('header' + owner) + ") pm.request.headers.upsert({key:" + v('header' + owner) +
                ",value:" + (csrf === 'invalid' ? "'invalid'" : v('token' + owner)) + "});");
        }
    }
    const after = [
        test('HTTP status', eq('pm.response.code', status)),
        'let envelope;',
        test('API response envelope', 'envelope=pm.response.json();' + eq('envelope.success', status < 400) +
            "pm.expect(envelope.message).to.be.a('string');" + eq("'data' in envelope", true)),
    ];
    if (message) after.push(test('Error message', eq('envelope.message', JSON.stringify(message))));
    if (field) after.push(test('Validation field', "pm.expect(envelope.data." + field + ").to.be.a('string');"));
    after.push('if (pm.response.code === ' + status + ' && envelope) { const data=envelope.data; ' + checks + ' }');
    if (owner === 'A' || owner === 'B') {
        after.push("const session = pm.response.headers.all().filter(h => h.key.toLowerCase() === 'set-cookie').map(h => h.value.match(/^DUKAN_SESSION=([^;]+)/)).find(Boolean); if (session) " + set('cookie' + owner, 'session[1]'));
    }
    const script = (listen, exec) => ({ listen, script: { type: 'text/javascript', exec } });
    item.push({ name, protocolProfileBehavior: { disableCookies: true, disableCookieJar: true },
        request: { method, url: '{{baseUrl}}' + endpoint, description: 'Expected HTTP ' + status + '.',
            header: raw === undefined ? [] : [{ key: 'Content-Type', value: 'application/json' }],
            ...(raw === undefined ? {} : { body: { mode: 'raw', raw, options: { raw: { language: 'json' } } } }) },
        event: [script('prerequest', before), script('test', after)] });
    metadata.set(name, { id, title, method, endpoint, status });
}

function authentication(owner, guard) {
    const csrfChecks = test('CSRF header and token', "pm.expect(data.headerName).to.be.a('string');pm.expect(data.token).to.be.a('string');") +
        set('header' + owner, 'data.headerName') + set('token' + owner, 'data.token');
    const init = owner === 'A' ? set('fixture', "''") + set('testPackageId', "''") +
        set('testPackageName', "'Redis verification ' + Date.now() + '-' + Math.random().toString(36).slice(2)") +
        set('updatedName', v('testPackageName') + "+' updated'") +
        set('upperName', v('testPackageName') + '.toUpperCase()') : '';
    add(owner + '01', 'Initial CSRF', 'GET', auth + 'csrf', 200, { owner, guard, checks: init + csrfChecks });
    add(owner + '02', 'Login', 'POST', auth + 'login', 200, {
        owner, guard: v('token' + owner) + ' && ' + v('owner' + owner + 'Email') + ' && ' + v('owner' + owner + 'Password'),
        raw: '{"email":"{{owner' + owner + 'Email}}","password":"{{owner' + owner + 'Password}}"}',
        checks: test('Owner identity and session timeout', eq('data.user.email', v('owner' + owner + 'Email')) +
            eq('data.sessionTimeout', 1800)) + 'if(data.user.email === ' + v('owner' + owner + 'Email') + ')' +
            '{' + set('authenticated' + owner, "'yes'") + '}'
    });
    add(owner + '03', 'Refresh CSRF', 'GET', auth + 'csrf', 200,
        { owner, guard: v('authenticated' + owner), checks: csrfChecks });
    const owned = 'data.some(b => b.id === Number(' + v('businessId') + '))';
    add(owner + '04', 'Check business ownership', 'GET', business, 200, { owner, guard: v('authenticated' + owner),
        checks: test('Business ownership', eq(owned, owner === 'A')) + 'if (' + (owner === 'A' ? '' : '!') + owned + ') {' +
            set('ownership' + owner, "'yes'") + '}' });
}

authentication('A', null);
add('A05', 'Read parent ingredient', 'GET', parent, 200, { guard: v('ownershipA'), checks:
    test('Parent identity and state', eq('data.id', 'Number(' + v('ingredientId') + ')') +
        eq('data.businessId', 'Number(' + v('businessId') + ')') + eq('data.active', true)) +
    'if (data.active && data.id === Number(' + v('ingredientId') + ') && data.businessId === Number(' + v('businessId') + ')) {' +
    set('baseUnit', 'data.baseUnit') + '}' });
add('A06', 'Read existing package', 'GET', list + '/{{existingPackageId}}', 200, { guard: v('baseUnit'), checks:
    test('Existing package scope', eq('data.id', 'Number(' + v('existingPackageId') + ')') +
        eq('data.businessId', 'Number(' + v('businessId') + ')') + eq('data.ingredientId', 'Number(' + v('ingredientId') + ')')) +
    'if(data.id === Number(' + v('existingPackageId') + ') && data.businessId === Number(' + v('businessId') + ') && data.ingredientId === Number(' + v('ingredientId') + ')) {' +
    set('existingName', 'data.packageName') + set('fixture', "'yes'") + '}' });
add('P00', 'Prime list', 'GET', list, 200, { guard: expectFixture, checks: test('List shape', "pm.expect(data).to.be.an('array');") });
add('P01', 'Create temporary package', 'POST', list, 201, { guard: expectFixture, raw: body(),
    checks: 'if(data.id > 0 && data.packageName === ' + v('testPackageName') + ' && data.id !== Number(' + v('existingPackageId') + ')) {' +
        set('testPackageId', 'String(data.id)') + '}' + packageFields(50, true) });
add('P02', 'Read list after create', 'GET', list, 200, { checks: member(true) + set('listSnapshot', 'JSON.stringify(data)') });
add('P03', 'Read list again', 'GET', list, 200,
    { checks: test('Identical cached list', eq('data', 'JSON.parse(' + v('listSnapshot') + ')')) });
add('P04', 'Active filter', 'GET', list + '?active=true', 200, { checks: member(true, true) });
add('P05', 'Archived filter', 'GET', list + '?active=false', 200, { checks: member(false, false) });
add('P06', 'Package details', 'GET', detail, 200, { checks: packageFields(50, true) });
add('P07', 'Package details again', 'GET', detail, 200, { checks: packageFields(50, true) });
const negative = (number, title, method, endpoint, status, options) =>
    add('N' + String(number).padStart(2, '0'), title, method, endpoint, status, options);
const conflict = 'Ingredient package already exists';
for (const [number, title, name] of [[1, 'Duplicate name', '{{testPackageName}}'],
    [2, 'Duplicate casing', '{{upperName}}'], [3, 'Duplicate whitespace', ' {{testPackageName}} ']]) {
    negative(number, title, 'POST', list, 409, { raw: body(name), message: conflict });
}
for (const [number, title, raw, field] of [
    [4, 'Empty name', body(''), 'packageName'], [5, 'Blank name', body('  '), 'packageName'],
    [6, 'Missing name', '{"quantityPerPackage":50}', 'packageName'],
    [7, 'Name over 100 characters', body('x'.repeat(101)), 'packageName'],
    [8, 'Missing quantity', '{"packageName":"{{testPackageName}}"}', 'quantityPerPackage'],
    [9, 'Zero quantity', body(undefined, 0), 'quantityPerPackage'],
    [10, 'Negative quantity', body(undefined, -1), 'quantityPerPackage'],
    [11, 'Wrong quantity type', body(undefined, 'invalid')],
    [12, 'Quantity precision', body(undefined, 100000000000), 'quantityPerPackage']
]) negative(number, title, 'POST', list, 400, { raw,
    message: field ? 'Invalid request parameters' : 'Invalid JSON request or unsupported field value' });
const other = (field, value) => list.replace('{{' + field + '}}', value);
const missingId = '9223372036854775807';
for (const [number, title, endpoint, status] of [
    [13, 'Missing business', other('businessId', missingId), 404],
    [14, 'Missing ingredient', other('ingredientId', missingId), 404],
    [15, 'Missing package', list + '/' + missingId, 404],
    [16, 'Negative business ID', other('businessId', '-1'), 400],
    [17, 'Negative ingredient ID', other('ingredientId', '-1'), 400],
    [18, 'Negative package ID', list + '/-1', 400],
    [19, 'Package under another ingredient', other('ingredientId', '{{otherIngredientId}}') + '/{{testPackageId}}', 404]
]) negative(number, title, 'GET', endpoint, status, {
    message: {13: 'Business not found', 14: 'Ingredient not found', 15: 'Ingredient package not found',
        19: 'Ingredient package not found'}[number] || 'Invalid request parameters',
    ...(number === 19 ? { guard: expectTemporary + ' && ' + v('otherIngredientId') } : {})
});
for (const [parameter, endpoint] of [['businessId', other('businessId', 'invalid')],
    ['ingredientId', other('ingredientId', 'invalid')], ['packageId', list + '/invalid']]) {
    add('N-ID-' + parameter, 'Non-numeric ' + parameter, 'GET', endpoint, 400,
        { message: 'Invalid value for parameter: ' + parameter });
}
negative(24, 'Missing cookie', 'GET', detail, 401, { owner: 'none', message: 'Authentication required' });
negative(25, 'Invalid cookie', 'GET', detail, 401, { owner: 'invalid', message: 'Authentication required' });
negative(26, 'Missing CSRF', 'PUT', detail, 403,
    { csrf: 'missing', raw: body(), message: 'Access denied or invalid CSRF token' });
negative(27, 'Invalid CSRF', 'PUT', detail, 403,
    { csrf: 'invalid', raw: body(), message: 'Access denied or invalid CSRF token' });
negative(29, 'Malformed JSON', 'POST', list, 400,
    { raw: '{', message: 'Invalid JSON request or unsupported field value' });
negative(30, 'Unsupported method', 'DELETE', detail, 405, { message: 'HTTP method is not supported' });
add('P08', 'Update temporary package', 'PUT', detail, 200, { raw: body('{{updatedName}}', 60), checks: packageFields(60, true) });
add('P09', 'Read updated list', 'GET', list, 200, { checks: member(true) +
    test('Updated list quantity', eq('Number(data.find(p => p.id === Number(' + v('testPackageId') + ')).quantityPerPackage)', 60)) });
add('P10', 'Read updated details', 'GET', detail, 200, { checks: packageFields(60, true) });
add('C01', 'Invalid update', 'PUT', detail, 400, { raw: body('{{updatedName}}', 0), message: 'Invalid request parameters' });
add('P11', 'Archive package', 'PATCH', detail + '/archive', 200, { checks: packageFields(60, false) });
add('P12', 'Read archived details', 'GET', detail, 200, { checks: packageFields(60, false) });
add('P13', 'Archived absent from active list', 'GET', list + '?active=true', 200, { checks: member(false, true) });
add('P14', 'Archived present in archived list', 'GET', list + '?active=false', 200, { checks: member(true, false) });
add('P15', 'Archived present in unfiltered list', 'GET', list, 200, { checks: member(true) });
add('P16', 'Archive again', 'PATCH', detail + '/archive', 200, { checks: packageFields(60, false) });
negative(20, 'Update archived package', 'PUT', detail, 400, { raw: body(), message: 'Archived ingredient package cannot be updated' });
negative(21, 'Create under archived parent', 'POST', other('ingredientId', '{{archivedIngredientId}}'), 400,
    { guard: expectTemporary + ' && ' + v('archivedIngredientId'), raw: body(), message: 'Ingredient is archived' });
negative(22, 'Restore under archived parent', 'PATCH', other('ingredientId', '{{archivedIngredientId}}') + '/{{archivedPackageId}}/restore', 400,
    { guard: expectTemporary + ' && ' + v('archivedIngredientId') + ' && ' + v('archivedPackageId'), message: 'Ingredient is archived' });
add('P17', 'Restore package', 'PATCH', detail + '/restore', 200, { checks: packageFields(60, true) });
add('P18', 'Read restored details', 'GET', detail, 200, { checks: packageFields(60, true) });
add('P19', 'Restored present in active list', 'GET', list + '?active=true', 200, { checks: member(true, true) });
add('P20', 'Restored absent from archive list', 'GET', list + '?active=false', 200, { checks: member(false, false) });
add('P21', 'Restore again', 'PATCH', detail + '/restore', 200, { checks: packageFields(60, true) });
negative(23, 'Duplicate on update', 'PUT', detail, 409,
    { guard: expectTemporary + ' && ' + v('existingName'), raw: body('{{existingName}}', 60), message: conflict });
authentication('B', expectTemporary + ' && ' + v('ownerBEmail') + ' && ' + v('ownerBPassword') +
    ' && ' + v('ownerAEmail') + ' !== ' + v('ownerBEmail'));
for (const [operation, method, endpoint, raw] of [
    ['list','GET',list], ['details','GET',detail], ['create','POST',list,body('{{testPackageName}} forbidden')],
    ['update','PUT',detail,body()], ['archive','PATCH',detail + '/archive'], ['restore','PATCH',detail + '/restore']
]) add('N28-' + operation, 'Reject Owner B ' + operation, method, endpoint, 404, { owner: 'B', raw,
    guard: expectTemporary + ' && ' + v('ownershipB') + " === 'yes'", message: 'Business not found',
    checks: test('No resource disclosed', eq('data', null)) });
add('P22', 'Read after ownership checks', 'GET', detail, 200, { checks: packageFields(60, true) });
add('Z01', 'Archive temporary package only', 'PATCH', detail + '/archive', 200,
    { checks: test('Temporary package archived', eq('data.active', false) + eq('data.id', 'Number(' + v('testPackageId') + ')')) });

const collection = { info: { name: 'Dukaan Khata - Part 11.10.3 Ingredient Package API Tests',
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
    description: 'Run in order. Separate run-local cookie jars are maintained for each owner. Optional fixture IDs are for disposable or read-only checks. The cleanup request archives only the generated package.' }, item };
const defaults = { baseUrl: 'http://localhost:8080', businessId: '1', ingredientId: '66', existingPackageId: '41',
    testPackageId: '', testPackageName: '', csrfToken: '', csrfHeaderName: '', ownerAEmail: '',
    ownerAPassword: '', ownerBEmail: '', ownerBPassword: '', otherIngredientId: '', archivedIngredientId: '', archivedPackageId: '' };
const environment = values => ({ name: 'Dukaan Khata Ingredient Package Verification',
    values: Object.entries(values).map(([key, value]) => ({ key, value, enabled: true, type: /Password|Token/.test(key) ? 'secret' : 'default' })),
    _postman_variable_scope: 'environment' });
function write(name, value) {
    fs.writeFileSync(path.join(reports, name), typeof value === 'string' ? value : JSON.stringify(value, null, 2) + '\n');
}
fs.mkdirSync(reports, { recursive: true });
write(prefix + 'Collection.json', collection);
write(prefix + 'Environment.json', environment(defaults));

const mode = process.argv[2];
if (mode && !['isolated', 'live'].includes(mode)) throw new Error('Use isolated or live.');
const rows = [];
const cacheRows = [];
const timestamp = () => new Date().toISOString();
const csv = (fields, data) => [fields, ...data.map(row => fields.map(f => row[f]))]
    .map(row => row.map(value => '"' + String(value ?? '').replaceAll('"', '""') + '"').join(',')).join('\n') + '\n';
const scope = mode === 'isolated' ? 'Disposable PostgreSQL and Redis' : 'Existing localhost environment';
const settings = { ...defaults };
const live = mode === 'live';
const redisContainer = live ? 'dukan-khata-redis' : 'dukankhata-package-verification';
function redis(...args) {
    const command = ['exec'];
    if (live && redisAuth) command.push('-e', 'REDISCLI_AUTH');
    command.push(redisContainer, 'redis-cli', '--raw');
    if (!live && process.env.PACKAGE_REDIS_DATABASE) command.push('-n', process.env.PACKAGE_REDIS_DATABASE);
    command.push(...args);
    const result = execFileSync('docker', command, { timeout: 5000, stdio: ['ignore','pipe','pipe'],
        env: { ...process.env, REDISCLI_AUTH: live ? redisAuth : '' } });
    if (/^(NOAUTH|WRONGPASS|ERR )/.test(result.toString())) throw new Error('Redis authentication or command failed');
    return result;
}
const redisAuth = process.env.REDISCLI_AUTH || process.env.REDIS_PASSWORD || '';
let fixtureRequests = 0;
let additionalRequests = 0;
function httpJar() {
    let cookie;
    let csrf;
    async function request(method, endpoint, data) {
        const result = await fetch(settings.baseUrl + endpoint, { method, redirect: 'error', signal: AbortSignal.timeout(15000),
            headers: { ...(cookie ? { Cookie: cookie } : {}), ...(csrf && method !== 'GET' ? { [csrf.headerName]: csrf.token } : {}),
                ...(data === undefined ? {} : { 'Content-Type': 'application/json' }) },
            body: data === undefined ? undefined : JSON.stringify(data) });
        const session = result.headers.getSetCookie().find(value => value.startsWith('DUKAN_SESSION='));
        if (session) cookie = session.split(';', 1)[0];
        return { code: result.status, envelope: await result.json() };
    }
    async function fetchCsrf() {
        const result = await request('GET', auth + 'csrf');
        assert.equal(result.code, 200);
        csrf = result.envelope.data;
    }
    return { request, fetchCsrf,
        sessionId: () => Buffer.from(cookie.split('=', 2)[1] + '=', 'base64').toString('utf8') };
}
async function seed() {
    settings.baseUrl = process.env.PACKAGE_ISOLATED_BASE_URL || 'http://127.0.0.1:18080';
    async function provision(owner) {
        const jar = httpJar();
        const email = 'package-' + randomUUID() + '@example.test';
        const password = randomUUID();
        async function send(method, endpoint, data, status = 201) {
            fixtureRequests++;
            const result = await jar.request(method, endpoint, data);
            assert.equal(result.code, status, 'Fixture endpoint ' + method + ' ' + endpoint);
            return result.envelope.data;
        }
        fixtureRequests++;
        await jar.fetchCsrf();
        await send('POST', auth + 'register', { name: 'Disposable owner ' + owner, email, password });
        await send('POST', auth + 'login', { email, password }, 200);
        fixtureRequests++;
        await jar.fetchCsrf();
        settings['owner' + owner + 'Email'] = email;
        settings['owner' + owner + 'Password'] = password;
        return send;
    }
    const a = await provision('A');
    const b = await provision('B');
    const owned = await a('POST', business, { name: 'Disposable A', businessType: 'Retail' });
    await b('POST', business, { name: 'Disposable B', businessType: 'Retail' });
    const ingredients = business + '/' + owned.id + '/ingredients';
    const createIngredient = name => a('POST', ingredients, { name, baseUnit: 'GRAM' });
    const primary = await createIngredient('Primary ingredient');
    const alternate = await createIngredient('Other ingredient');
    const archived = await createIngredient('Parent for archive tests');
    const existing = await a('POST', ingredients + '/' + primary.id + '/packages',
        { packageName: 'Existing fixture', quantityPerPackage: 10 });
    const archivedPackage = await a('POST', ingredients + '/' + archived.id + '/packages',
        { packageName: 'Archived-parent fixture', quantityPerPackage: 10 });
    await a('PATCH', ingredients + '/' + archived.id + '/packages/' + archivedPackage.id + '/archive', undefined, 200);
    await a('PATCH', ingredients + '/' + archived.id + '/archive', undefined, 200);
    Object.assign(settings, { businessId: String(owned.id), ingredientId: String(primary.id),
        existingPackageId: String(existing.id), otherIngredientId: String(alternate.id),
        archivedIngredientId: String(archived.id), archivedPackageId: String(archivedPackage.id) });
    return async () => {
        await a('PATCH', ingredients + '/' + archived.id + '/restore', undefined, 200);
        await a('PATCH', ingredients + '/' + primary.id + '/packages/' + existing.id + '/archive', undefined, 200);
    };
}

async function seedLiveFixtures() {
    const jar = httpJar();
    const endpoint = business + '/' + settings.businessId + '/ingredients';
    async function send(method, route, data, status = 200) {
        fixtureRequests++;
        const result = await jar.request(method, route, data);
        assert.equal(result.code, status, 'Live fixture endpoint ' + method + ' ' + route);
        assert.equal(result.envelope.success, true);
        return result.envelope.data;
    }
    fixtureRequests++;
    await jar.fetchCsrf();
    await send('POST', auth + 'login', { email: settings.ownerAEmail, password: settings.ownerAPassword });
    fixtureRequests++;
    await jar.fetchCsrf();
    const ownsBusiness = (await send('GET', business)).some(item => item.id === Number(settings.businessId) && item.active);
    assert.ok(ownsBusiness, 'Owner A must own the active business');
    const ingredient = await send('GET', endpoint + '/' + settings.ingredientId);
    assert.ok(ingredient.active && ingredient.businessId === Number(settings.businessId));
    const existing = await send('GET', endpoint + '/' + settings.ingredientId + '/packages/' + settings.existingPackageId);
    assert.equal(existing.ingredientId, ingredient.id);
    const fixture = await send('POST', endpoint,
        { name: 'Disposable archive verification ' + randomUUID(), baseUnit: ingredient.baseUnit }, 201);
    assert.notEqual(fixture.id, ingredient.id);
    const fixturePath = endpoint + '/' + fixture.id;
    const child = await send('POST', fixturePath + '/packages',
        { packageName: 'Disposable archived package ' + randomUUID(), quantityPerPackage: 10 }, 201);
    assert.notEqual(child.id, existing.id);
    await send('PATCH', fixturePath + '/packages/' + child.id + '/archive');
    await send('PATCH', fixturePath + '/archive');
    Object.assign(settings, { otherIngredientId: String(fixture.id), archivedIngredientId: String(fixture.id),
        archivedPackageId: String(child.id) });
    return async () => send('PATCH', fixturePath + '/restore');
}

const cacheChecks = {
    P00: 'Prime list', P01: 'Create evicts list', P02: 'List miss repopulates', P03: 'List hit',
    P04: 'Active filter shares list', P05: 'Archived filter shares list', P06: 'Details miss populates', P07: 'Details hit',
    P08: 'Update evicts list and details', P10: 'Updated values cached', C01: 'Invalid update preserves both values',
    P11: 'Archive evicts list and details', P15: 'Archived values cached', P16: 'Repeat archive preserves both',
    P17: 'Restore evicts list and details', P20: 'Restored values cached', P21: 'Repeat restore preserves both',
    P22: 'Ownership probes preserve cached values'
};
function runNewman(newman) {
    const suffix = 'business:' + settings.businessId + ':ingredient:' + settings.ingredientId;
    const listKey = 'dukankhata:cache:ingredientPackages::' + suffix;
    const detailsPrefix = 'dukankhata:cache:ingredientPackageDetails::' + suffix + ':package:';
    let packageId;
    let before;
    let beforeTtl;
    let ownerBefore;
    const snapshots = () => [redis('GET', listKey), ...(packageId ? [redis('GET', detailsPrefix + packageId)] : [])];
    const populated = entries => assert.ok(entries.every(buffer => buffer.length > 1));
    const evicted = entries => assert.ok(entries.every(buffer => buffer.length === 1));
    const ttl = key => Number(redis('TTL', key).toString().trim());
    const pttl = key => Number(redis('PTTL', key).toString().trim());
    const fresh = key => assert.ok(ttl(key) >= 290 && ttl(key) <= 300);
    const unchanged = (a, b) => assert.deepEqual(a, b);
    const observations = new Map();
    const current = name => {
        if (!observations.has(name)) observations.set(name, { assertions: [], httpStatus: null });
        return observations.get(name);
    };
    return new Promise((resolve, reject) => {
        const execution = newman.run({ collection, environment: environment(settings), reporters: [],
            timeoutRequest: 15000, insecure: false, ignoreRedirects: true }, (error, summary) => {
            if (error) return reject(error);
            for (const [name, info] of metadata) {
                const observed = observations.get(name);
                const failed = observed?.assertions.filter(assertion => !assertion.passed) || [];
                const actual = observed?.httpStatus;
                rows.push({ testId: info.id, name: info.title, method: info.method, endpoint: info.endpoint,
                    expected: 'HTTP ' + info.status, actual: actual ? 'HTTP ' + actual : 'Prerequisite unavailable',
                    httpStatus: actual ?? null, cacheBehavior: cacheChecks[info.id] || '',
                    status: !actual ? 'BLOCKED' : failed.length || actual !== info.status ? 'FAILED' : 'PASSED',
                    reason: actual ? failed.map(failure => failure.name).join(', ') :
                        'Required authenticated state or fixture unavailable',
                    timestamp: observed?.timestamp || timestamp(),
                    assertions: observed?.assertions || [] });
            }
            resolve({ requests: summary.run.stats.requests.total, assertions: summary.run.stats.assertions,
                failures: summary.run.failures.length, packageId });
        });
        execution.on('assertion', (error, event) => {
            current(event.item.name).assertions.push({ name: event.assertion, passed: !error });
        });
        execution.on('beforeRequest', (error, event) => {
            const id = metadata.get(event.item.name)?.id;
            before = undefined;
            beforeTtl = undefined;
            if (!cacheChecks[id] || id === 'P22' || (live && !redisAuth)) return;
            try {
                before = snapshots();
                if (id === 'P03' || id === 'P07') beforeTtl = pttl(id === 'P03' ? listKey : detailsPrefix + packageId);
            } catch { /* Redis availability is reported below. */ }
        });
        execution.on('request', (error, event) => {
            const name = event.item.name;
            const result = current(name);
            result.httpStatus = event.response?.code ?? null;
            result.timestamp = timestamp();
            const id = metadata.get(name)?.id;
            if (id === 'P01' && result.httpStatus === 201) packageId = event.response.json().data.id;
            if (!cacheChecks[id] || !result.httpStatus) return;
            if (live && !redisAuth) {
                cacheRows.push({ testId: id, name: cacheChecks[id], method: metadata.get(name).method,
                    endpoint: metadata.get(name).endpoint, expected: cacheChecks[id], httpStatus: result.httpStatus,
                    status: 'BLOCKED', reason: 'Existing Redis credentials unavailable', timestamp: result.timestamp });
                return;
            }
            let status = 'PASSED';
            let reason = '';
            try {
                assert.equal(result.httpStatus, metadata.get(name).status);
                const after = snapshots();
                switch (id) {
                    case 'P00': populated(after); fresh(listKey); break;
                    case 'P01': populated(before.slice(0, 1)); evicted(after); break;
                    case 'P02': evicted(before.slice(0, 1)); populated(after.slice(0, 1)); fresh(listKey); break;
                    case 'P06': evicted(before.slice(1)); populated(after); fresh(detailsPrefix + packageId); break;
                    case 'P03': case 'P07': {
                        const remaining = pttl(id === 'P03' ? listKey : detailsPrefix + packageId);
                        assert.ok(remaining > 0 && remaining <= beforeTtl);
                        populated(before.slice(0, id === 'P03' ? 1 : 2));
                        unchanged(before, after);
                        break;
                    }
                    case 'P04': case 'P05':
                        populated(before.slice(0, 1));
                        unchanged(before, after);
                        assert.equal(redis('--scan', '--pattern', listKey + '*').toString().trim(), listKey);
                        break;
                    case 'C01': case 'P16': case 'P21':
                        populated(before);
                        unchanged(before, after); break;
                    case 'P08': case 'P11': case 'P17': populated(before); evicted(after); break;
                    case 'P10': {
                        const updatedName = Buffer.from(event.response.json().data.packageName);
                        populated(after);
                        assert.ok(after.every(buffer => buffer.includes(updatedName)));
                        break;
                    }
                    case 'P15': populated(after); break;
                    case 'P20': populated(after); ownerBefore = after; break;
                    case 'P22': populated(after); unchanged(ownerBefore, after); break;
                }
            } catch (error) {
                status = 'FAILED';
                reason = error instanceof assert.AssertionError ? 'HTTP or Redis lifecycle assertion failed' : 'Redis check unavailable';
            }
            cacheRows.push({ testId: id, name: cacheChecks[id], method: metadata.get(name).method,
                endpoint: metadata.get(name).endpoint, expected: cacheChecks[id], actual: status === 'PASSED' ? cacheChecks[id] : '',
                httpStatus: result.httpStatus, status, reason, timestamp: result.timestamp });
            if (id === 'P22' && !live && process.env.PACKAGE_ISOLATED_DB) verifyOwnershipDatabase(packageId);
        });
    });
}

function verifyOwnershipDatabase(packageId) {
    const expected = 'Owner A package unchanged and no unauthorized package inserted';
    let status = 'PASSED';
    let reason = '';
    let actual = '';
    try {
        const businessId = Number(settings.businessId);
        const ingredientId = Number(settings.ingredientId);
        assert.ok([businessId, ingredientId, packageId].every(Number.isSafeInteger));
        const sql = 'SELECT count(*), count(*) FILTER (WHERE id = ' + packageId +
            " AND quantity_per_package = 60 AND active AND lower(package_name) LIKE '% updated') " +
            'FROM dukan_khata.ingredient_packages WHERE business_id = ' + businessId +
            ' AND ingredient_id = ' + ingredientId;
        const value = execFileSync('docker', ['exec', 'dukankhata-package-postgres', 'psql', '-U', 'postgres',
            '-d', process.env.PACKAGE_ISOLATED_DB, '-Atc', sql], { timeout: 5000, stdio: ['ignore', 'pipe', 'pipe'] });
        actual = value.toString().trim() === '2|1' ? expected : 'Unexpected row count or package state';
        assert.equal(actual, expected);
    } catch (error) {
        status = error instanceof assert.AssertionError ? 'FAILED' : 'BLOCKED';
        reason = status === 'FAILED' ? 'Unexpected isolated database state' : 'Isolated PostgreSQL inspection unavailable';
    }
    cacheRows.push({ testId: 'OWN-DB', name: 'Owner B database isolation', method: 'GET',
        endpoint: detail, expected, actual, httpStatus: 200, status, reason, timestamp: timestamp() });
}

async function expiration(packageId) {
    const jar = httpJar();
    const endpoint = business + '/' + settings.businessId + '/ingredients/' + settings.ingredientId + '/packages';
    const details = endpoint + '/' + packageId;
    const scope = 'business:' + settings.businessId + ':ingredient:' + settings.ingredientId;
    const keyList = 'dukankhata:cache:ingredientPackages::' + scope;
    const keyDetail = 'dukankhata:cache:ingredientPackageDetails::' + scope + ':package:' + packageId;
    const ttl = key => Number(redis('TTL', key).toString().trim());
    const get = async url => {
        additionalRequests++;
        const result = await jar.request('GET', url);
        assert.equal(result.code, 200);
        return result.envelope.data;
    };
    const addCache = (testId, name, actual) => {
        cacheRows.push({ testId, name, method: 'GET', endpoint, expected: name, actual, httpStatus: 200,
            status: 'PASSED', reason: '', timestamp: timestamp() });
        saveReports();
    };
    additionalRequests++;
    await jar.fetchCsrf();
    additionalRequests++;
    assert.equal((await jar.request('POST', auth + 'login', {
        email: settings.ownerAEmail, password: settings.ownerAPassword })).code, 200);
    const originalList = await get(endpoint);
    const originalDetail = await get(details);
    const before = [ttl(keyList), ttl(keyDetail)];
    assert.ok(before.every(value => value >= 285 && value <= 300));
    await new Promise(resolve => setTimeout(resolve, 2200));
    const after = [ttl(keyList), ttl(keyDetail)];
    assert.ok(after.every((value, index) => value > 0 && value < before[index]));
    addCache('TTL01', 'Cache TTL starts at 300 seconds and decreases', before.join('/') + ' to ' + after.join('/') + ' seconds');
    await new Promise(resolve => setTimeout(resolve, (Math.max(...after) + 2) * 1000));
    assert.equal(ttl(keyList), -2);
    assert.equal(ttl(keyDetail), -2);
    const sessionTtl = ttl('dukankhata:session:sessions:' + jar.sessionId());
    assert.ok(sessionTtl > 0 && sessionTtl < 1800);
    addCache('TTL02', 'Both cache keys expire independently of the session', 'Both Redis keys absent and session still live');
    assert.deepEqual(await get(endpoint), originalList);
    assert.deepEqual(await get(details), originalDetail);
    assert.ok([ttl(keyList), ttl(keyDetail)].every(value => value >= 290 && value <= 300));
    addCache('TTL03', 'GET recreates both keys with equivalent data and fresh TTL', 'Both values and TTL verified');
}

let summary;
function saveReports() {
    const tag = live ? 'Live-' : '';
    const report = { runner: 'Newman', scope, ...summary, fixtureRequests, additionalRequests, scenarios: rows };
    write('Part-11.10.3.8-' + tag + 'Postman-Test-Report.json', report);
    write('Part-11.10.3.7-' + tag + 'Redis-Cache-Report.csv', csv(
        ['testId','name','method','endpoint','expected','actual','httpStatus','status','reason','timestamp'], cacheRows));
}

if (mode) {
    try {
        const newmanPath = path.join(os.tmpdir(), 'dukankhata-newman', 'node_modules', 'newman');
        const newman = createRequire(import.meta.url)(process.env.NEWMAN_MODULE || newmanPath);
        let cleanup;
        if (live) {
            settings.baseUrl = process.env.PACKAGE_LIVE_BASE_URL || defaults.baseUrl;
            for (const owner of ['A', 'B']) for (const field of ['Email', 'Password']) {
                settings['owner' + owner + field] = process.env['OWNER_' + owner + '_' + field.toUpperCase()] || '';
            }
            if (!settings.ownerAEmail || !settings.ownerAPassword) throw new Error('Live owner environment variables are unavailable');
            if (process.env.PACKAGE_LIVE_FIXTURES === 'true') cleanup = await seedLiveFixtures();
        } else {
            cleanup = await seed();
        }
        try {
            summary = await runNewman(newman);
            saveReports();
            console.log(JSON.stringify({ ...summary, fixtureRequests, cacheChecks: cacheRows.length }));
            if (summary.packageId && !summary.failures && process.env.RUN_PACKAGE_EXPIRATION === 'true') await expiration(summary.packageId);
        } finally {
            if (cleanup) {
                await cleanup();
                saveReports();
            }
        }
        if (summary.failures || cacheRows.some(row => row.status === 'FAILED') || rows.some(row => row.status !== 'PASSED')) {
            process.exitCode = 1;
        }
    } catch (error) {
        if (summary) {
            cacheRows.push({ testId: 'TTL', name: 'Redis expiration verification', status: 'FAILED',
                reason: 'Expiration, recreation or cleanup assertion failed', timestamp: timestamp() });
            saveReports();
        }
        console.error(error instanceof assert.AssertionError ? error.message : 'Runner failed: ' + error.name);
        process.exitCode = 1;
    }
}

import request from '@/utils/request'

const base = '/system/user-organizations'
const user = id => base + '/users/' + id
const member = (id, org) => user(id) + '/memberships/' + org
const grant = (id, org, key) => member(id, org) + '/roles/' + key

export const getMemberships = id => request.get(user(id))
export const getUserGrants = id => request.get(user(id) + '/roles')
export const getOrganizationUsers = org => request.get(base + '/organizations/' + org + '/users')
export const getOrganizationGrants = org => request.get(base + '/organizations/' + org + '/roles')
export const addMembership = (id, organizationId) => request.post(user(id) + '/memberships', { organizationId })
export const moveMembership = (id, org, organizationId) => request.put(member(id, org), { organizationId })
export const setPrimary = (id, org) => request.put(member(id, org) + '/primary')
export const setMembershipStatus = (id, org, status) => request.put(member(id, org) + '/status', { status })
export const removeMembership = (id, org) => request.delete(member(id, org))
export const grantRole = (id, org, roleId, expiresAt) => request.post(member(id, org) + '/roles', { roleId, expiresAt })
export const changeRole = (id, org, key, roleId, expiresAt) => request.put(grant(id, org, key), { roleId, expiresAt, updateExpiry:true })
export const setGrantStatus = (id, org, key, status) => request.put(grant(id, org, key) + '/status', { status })
export const revokeRole = (id, org, key) => request.delete(grant(id, org, key))

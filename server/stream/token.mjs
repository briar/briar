export async function issue(header, verify, stream) {
  const match = /^Bearer (\S+)$/.exec(header || '');
  if (!match) throw Error('Authentication required');
  const { uid, email_verified } = await verify(match[1]);
  if (email_verified !== true || typeof uid !== 'string' || !/^[a-zA-Z0-9_-]{1,64}$/.test(uid)) throw Error('Invalid account');
  return { userId: uid, token: stream.generateUserToken({ user_id: uid, validity_in_seconds: 900 }) };
}

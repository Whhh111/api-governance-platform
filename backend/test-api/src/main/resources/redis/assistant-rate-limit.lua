local ttl = redis.call('PTTL', KEYS[1])
if ttl < 0 then
    redis.call('SET', KEYS[1], '1', 'EX', ARGV[2])
    return 0
end

local count = tonumber(redis.call('GET', KEYS[1]))
if count >= tonumber(ARGV[1]) then
    return math.max(1, ttl)
end

redis.call('INCR', KEYS[1])
return 0

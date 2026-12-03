if redis.call('EXISTS', KEYS[1]) == 1 then
    return 0
end

redis.call('ZADD', KEYS[1], unpack(ARGV, 2))
return redis.call('EXPIRE', KEYS[1], ARGV[1])
